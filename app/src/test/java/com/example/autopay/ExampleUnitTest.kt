package com.example.autopay

import com.example.autopay.data.*
import com.example.autopay.ui.*
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
    @Test fun debtAndCarFilter() {
        val fine = Service(carId = 1, kind = PaymentType.FINE, label = "test", cost = 75000)
        val trip = fine.copy(kind = PaymentType.TOLL, cost = 32000)
        val bills = listOf(fine, fine.copy(carId = 2), fine.copy(paidAt = 1), trip,
            trip.copy(paidAt = 1), fine.copy(kind = PaymentType.INSURANCE))
        assertEquals(150000L, bills.debt(PaymentType.FINE))
        assertEquals(32000L, bills.debt(PaymentType.TOLL))
        assertEquals(75000L, bills.forCar(PaymentType.FINE, 2).debt(PaymentType.FINE))
        assertTrue(bills.forCar(PaymentType.TOLL, 2).isEmpty())
        assertEquals(0L, listOf(fine.copy(paidAt = 1)).debt(PaymentType.FINE))
    }
    @Test fun localReminderTimes() {
        val session = Service(carId = 1, kind = PaymentType.PARKING, label = "P",
            cost = 8000, untilDate = 2 * DAY, paidAt = 1L)
        assertEquals(2 * DAY - 600000L, session.reminderTime())
        assertEquals(DAY, session.copy(kind = PaymentType.INSURANCE).reminderTime())
        assertNull(session.copy(paidAt = 0).reminderTime())
        assertNull(session.copy(kind = PaymentType.TOLL).reminderTime())
    }
    @Test fun precision() {
        assertEquals(500001L, kopecks("5000,01"))
        assertEquals(10L, kopecks("0.1"))
    }
    @Test fun invalidAmounts() {
        listOf("", "0", "-1", "1.999", "1e10", "x").forEach { assertNull(kopecks(it)) }
    }
    @Test fun keyboardLayouts() {
        assertEquals("А123ВС777", normalizePlate("a123bc 777"))
        assertEquals("А123ВС777", normalizePlate("а123Bс-777"))
        assertFalse(validPlate(normalizePlate("Z123BC77")))
    }
    @Test fun plateFormat() {
        assertTrue(validPlate("А123ВС777"))
        assertFalse(validPlate("123"))
    }
    @Test fun daysRemaining() {
        assertEquals(2L, remaining(DAY + 1, 0))
        assertEquals(0L, remaining(1, DAY))
    }
}
