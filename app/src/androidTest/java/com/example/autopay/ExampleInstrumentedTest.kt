package com.example.autopay

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.example.autopay.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class ExampleInstrumentedTest {
    @Test fun walletAndRestart() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-${System.nanoTime()}.db"
        fun open() = Room.databaseBuilder<AppDatabase>(ctx, name).setDriver(AndroidSQLiteDriver()).build()
        val db = open()
        val dao = db.ledger()
        dao.start("Demo", CarEntity(userId = 0, plate = "А123ВС77", brand = "Test", sts = ""), listOf("fine","road","deposit"))
        val uid = dao.account().first()!!.id
        val fine = dao.services(uid).first().first { it.kind == PaymentType.FINE }
        val results = List(2) { async(Dispatchers.IO) { dao.pay(uid, fine.id, "fine") } }.awaitAll()
        assertEquals(1, results.count { it == Outcome.SUCCESS })
        assertEquals(1, results.count { it == Outcome.DUPLICATE })
        val parking = Service(carId = fine.carId, kind = PaymentType.PARKING, label = "lot",
            cost = 8000, untilDate = System.currentTimeMillis() + 3600000, period = 3600000)
        assertEquals(Outcome.LOW, dao.park(uid, parking.copy(cost = 999999), "lot"))
        assertEquals(2, dao.services(uid).first().size)
        assertEquals(Outcome.SUCCESS, dao.park(uid, parking, "lot"))
        assertEquals(Outcome.DUPLICATE, dao.park(uid, parking, "lot"))
        val session = dao.services(uid).first().first()
        assertEquals(Outcome.SUCCESS, dao.extend(uid, session, session.period, "extra"))
        assertEquals(Outcome.DUPLICATE, dao.extend(uid, session, session.period, "extra"))
        assertEquals(Outcome.SUCCESS, dao.topUp(uid, 1, "cent"))
        db.close()
        val again = open()
        assertEquals(409001L, again.ledger().account().first()!!.balance)
        assertEquals(5, again.paymentDao().observeByUser(uid).first().size)
        val ledger = again.ledger()
        val active = ledger.services(uid).first().first()
        assertEquals(Outcome.SUCCESS, ledger.extend(uid, active, 0, "finish"))
        val policy = Service(carId = fine.carId, kind = PaymentType.INSURANCE, label = "policy",
            cost = 10000, untilDate = System.currentTimeMillis() + 86400000L)
        val id = ledger.add(policy)
        assertEquals(Outcome.SUCCESS, ledger.pay(uid, id, "policy"))
        val paid = ledger.services(uid).first().first()
        assertEquals(Outcome.SUCCESS, ledger.extend(uid, paid, 365L * 86400000, "renew"))
        assertEquals(389001L, ledger.account().first()!!.balance)
        assertEquals(policy.untilDate + 365L * 86400000, ledger.services(uid).first().first().untilDate)
        ledger.remove(fine.carId)
        assertTrue(ledger.services(uid).first().isEmpty())
        assertEquals(7, again.paymentDao().observeByUser(uid).first().size)
        again.close()
        ctx.deleteDatabase(name)
        Unit
    }
}
