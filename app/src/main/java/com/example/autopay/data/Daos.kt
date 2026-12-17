package com.example.autopay.data

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert
    suspend fun insert(user: UserEntity): Long

    @Update
    suspend fun update(user: UserEntity)

    @Query("SELECT * FROM users WHERE phone = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id")
    fun observeById(id: Long): Flow<UserEntity?>

    @Query("UPDATE users SET balance = balance + :delta WHERE id = :id")
    suspend fun changeBalance(id: Long, delta: Int)
}

@Dao
interface CarDao {
    @Insert
    suspend fun insert(car: CarEntity): Long

    @Delete
    suspend fun delete(car: CarEntity)

    @Query("SELECT * FROM cars WHERE userId = :userId ORDER BY id DESC")
    fun observeByUser(userId: Long): Flow<List<CarEntity>>

    @Query(
        "SELECT * FROM cars WHERE userId = :userId " +
                "AND plate LIKE '%' || :query || '%' ORDER BY id DESC"
    )
    fun search(userId: Long, query: String): Flow<List<CarEntity>>

    @Query("SELECT * FROM cars WHERE plate = :plate LIMIT 1")
    suspend fun findByPlate(plate: String): CarEntity?

    @Query("SELECT * FROM cars ORDER BY id DESC")
    fun getAllCars(): Flow<List<CarEntity>>
}

@Dao
interface FineDao {
    @Insert
    suspend fun insertAll(fines: List<FineEntity>)

    @Query("SELECT * FROM fines WHERE carId = :carId ORDER BY date DESC")
    fun observeByCar(carId: Long): Flow<List<FineEntity>>

    @Query("UPDATE fines SET isPaid = 1 WHERE id = :id")
    suspend fun markPaid(id: Long)

    @Query("SELECT COUNT(*) FROM fines WHERE carId = :carId")
    suspend fun countByCar(carId: Long): Int
}

@Dao
interface InsuranceDao {
    @Insert
    suspend fun insert(insurance: InsuranceEntity): Long

    @Update
    suspend fun update(insurance: InsuranceEntity)

    @Query("SELECT * FROM insurances WHERE carId = :carId LIMIT 1")
    fun observeByCar(carId: Long): Flow<InsuranceEntity?>

    @Query("SELECT * FROM insurances")
    suspend fun getAll(): List<InsuranceEntity>
}

@Dao
interface PaymentDao {
    @Insert
    suspend fun insert(payment: PaymentEntity): Long

    @Query("SELECT * FROM payments WHERE userId = :userId ORDER BY date DESC")
    fun observeByUser(userId: Long): Flow<List<PaymentEntity>>
}

@Dao
interface PlateOrderDao {
    @Insert
    suspend fun insert(order: PlateOrderEntity): Long

    @Query("SELECT * FROM plate_orders WHERE userId = :userId ORDER BY date DESC")
    fun observeByUser(userId: Long): Flow<List<PlateOrderEntity>>
}