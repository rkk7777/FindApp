package com.example.autopay.data

import androidx.room3.*
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow

// Amounts in kopecks. Parking is prepaid.
@Entity(tableName = "services")
data class Service(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long,
    val kind: String,
    val label: String,
    val cost: Long,
    val created: Long = System.currentTimeMillis(),
    val untilDate: Long = 0,
    val period: Long = 0,
    val paidAt: Long = 0
)

val upgrade = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("""CREATE TABLE services (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            carId INTEGER NOT NULL, kind TEXT NOT NULL, label TEXT NOT NULL, cost INTEGER NOT NULL,
            created INTEGER NOT NULL, untilDate INTEGER NOT NULL, paidAt INTEGER NOT NULL, period INTEGER NOT NULL DEFAULT 0)""")
        for (field in listOf("model", "year", "vin", "photo")) {
            connection.execSQL("ALTER TABLE cars ADD COLUMN $field TEXT NOT NULL DEFAULT ''")
        }
        connection.execSQL("ALTER TABLE payments ADD COLUMN carId INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("UPDATE users SET balance=balance*100")
        connection.execSQL("UPDATE payments SET amount=amount*100")
        connection.execSQL("""INSERT INTO services(carId,kind,label,cost,created,untilDate,paidAt)
            SELECT carId,'FINE',description,amount*100,date,0,CASE WHEN isPaid THEN date ELSE 0 END FROM fines""")
        connection.execSQL("""INSERT INTO services(carId,kind,label,cost,created,untilDate,paidAt)
            SELECT carId,'INSURANCE',company,price*100,0,validUntil,1 FROM insurances""")
    }
}

fun kopecks(input: String): Long? {
    val value = input.trim().replace(',', '.')
    if (!Regex("[0-9]{1,14}([.][0-9]{1,2})?").matches(value)) return null
    return value.toBigDecimal().movePointRight(2).toLong().takeIf { it > 0 }
}

fun normalizePlate(input: String): String = buildString {
    val latin = "ABEKMHOPCTYX"
    val russian = "АВЕКМНОРСТУХ"
    for (letter in input.uppercase()) {
        if (letter.isWhitespace() || letter == '-') continue
        val index = latin.indexOf(letter)
        append(if (index < 0) letter else russian[index])
    }
}

fun validPlate(value: String) = Regex("[АВЕКМНОРСТУХ][0-9]{3}[АВЕКМНОРСТУХ]{2}[0-9]{2,3}").matches(value)

enum class Outcome { SUCCESS, DUPLICATE, LOW, INVALID }

@Dao
abstract class Ledger {
    @Query("SELECT * FROM users ORDER BY id LIMIT 1")
    abstract fun account(): Flow<UserEntity?>

    @Query("SELECT s.* FROM services s JOIN cars c ON s.carId=c.id WHERE c.userId=:uid ORDER BY s.id DESC")
    abstract fun services(uid: Long): Flow<List<Service>>

    @Query("UPDATE users SET name=:name, phone=:phone WHERE id=:uid")
    abstract suspend fun updateProfile(uid: Long, name: String, phone: String)

    @Insert protected abstract suspend fun insertUser(value: UserEntity): Long
    @Insert protected abstract suspend fun insertCar(value: CarEntity): Long
    @Insert protected abstract suspend fun record(value: PaymentEntity)
    @Insert abstract suspend fun add(value: Service): Long
    @Update abstract suspend fun edit(value: CarEntity)

    @Query("DELETE FROM services WHERE carId=:id")
    protected abstract suspend fun clearServices(id: Long)
    @Query("DELETE FROM cars WHERE id=:id")
    protected abstract suspend fun clearCar(id: Long)

    @Transaction
    open suspend fun remove(id: Long) {
        clearServices(id)
        clearCar(id)
    }

    @Query("SELECT COUNT(*) FROM users")
    protected abstract suspend fun countUsers(): Int

    @Transaction
    open suspend fun start(name: String, sample: CarEntity?, labels: List<String>) {
        if (countUsers() != 0) return
        val uid = insertUser(UserEntity(name = name, phone = "demo", passwordHash = ""))
        if (sample != null) {
            val car = insertCar(sample.copy(userId = uid))
            add(Service(carId = car, kind = PaymentType.FINE, label = labels[0], cost = 75000))
            add(Service(carId = car, kind = PaymentType.TOLL, label = labels[1], cost = 32000))
            topUp(uid, 500000, labels[2])
        }
    }

    @Query("UPDATE users SET balance=balance+:delta WHERE id=:uid AND balance+:delta BETWEEN 0 AND 9999999999999999")
    protected abstract suspend fun change(uid: Long, delta: Long): Int

    @Transaction
    open suspend fun topUp(uid: Long, amount: Long, title: String): Outcome {
        if (amount !in 1..9999999999999999L || change(uid, amount) != 1) return Outcome.INVALID
        record(PaymentEntity(userId = uid, type = PaymentType.TOP_UP, title = title,
            amount = amount, method = PaymentMethod.BALANCE, date = System.currentTimeMillis()))
        return Outcome.SUCCESS
    }

    @Query("UPDATE services SET untilDate=:end WHERE id=:id AND untilDate=:old")
    protected abstract suspend fun resize(id: Long, old: Long, end: Long): Int

    @Query("SELECT COUNT(*) FROM services WHERE carId=:car AND kind='PARKING' AND untilDate>:now")
    protected abstract suspend fun active(car: Long, now: Long): Int

    @Transaction
    open suspend fun park(uid: Long, value: Service, title: String): Outcome {
        if (active(value.carId, System.currentTimeMillis()) > 0) return Outcome.DUPLICATE
        val id = add(value)
        val result = pay(uid, id, title)
        if (result != Outcome.SUCCESS) discard(id)
        return result
    }

    @Query("DELETE FROM services WHERE id=:id")
    protected abstract suspend fun discard(id: Long)

    @Transaction
    open suspend fun extend(uid: Long, original: Service, duration: Long, title: String): Outcome {
        val current = lookup(uid, original.id) ?: return Outcome.INVALID
        if (current != original || current.paidAt == 0L) return Outcome.DUPLICATE
        val now = System.currentTimeMillis()
        if (current.kind == PaymentType.PARKING && current.untilDate <= now) return Outcome.INVALID
        when (current.kind) {
            PaymentType.PARKING -> if (duration != 0L && duration != current.period) return Outcome.INVALID
            PaymentType.INSURANCE -> if (duration != 365L * 86400000L) return Outcome.INVALID
            else -> return Outcome.INVALID
        }
        val cost = current.cost
        if (duration > 0 && (cost <= 0 || change(uid, -cost) != 1)) return Outcome.LOW
        val end = if (duration == 0L) now else maxOf(now, current.untilDate) + duration
        check(resize(current.id, current.untilDate, end) == 1)
        if (duration > 0) record(PaymentEntity(userId = uid, type = current.kind, title = title,
            carId = current.carId, amount = -cost, method = PaymentMethod.BALANCE, date = now))
        return Outcome.SUCCESS
    }

    @Query("SELECT * FROM services WHERE id=:id AND carId IN (SELECT id FROM cars WHERE userId=:uid)")
    protected abstract suspend fun lookup(uid: Long, id: Long): Service?

    @Query("UPDATE services SET paidAt=:now WHERE id=:id AND paidAt=0")
    protected abstract suspend fun settle(id: Long, now: Long): Int

    @Transaction
    open suspend fun pay(uid: Long, id: Long, title: String): Outcome {
        val bill = lookup(uid, id) ?: return Outcome.INVALID
        if (bill.paidAt != 0L) return Outcome.DUPLICATE
        if (bill.cost <= 0) return Outcome.INVALID
        if (change(uid, -bill.cost) != 1) return Outcome.LOW
        val now = System.currentTimeMillis()
        if (bill.kind == PaymentType.INSURANCE && bill.untilDate <= now && bill.period > 0) {
            check(resize(id, bill.untilDate, now + bill.period) == 1)
        }
        check(settle(id, now) == 1) // Throw to roll back the debit on conflict.
        record(PaymentEntity(userId = uid, type = bill.kind, title = title,
            carId = bill.carId, amount = -bill.cost, method = PaymentMethod.BALANCE, date = now))
        return Outcome.SUCCESS
    }
}
