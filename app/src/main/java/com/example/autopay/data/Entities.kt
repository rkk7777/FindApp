package com.example.autopay.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

object PaymentMethod {
    const val CARD = "CARD"
    const val BALANCE = "BALANCE"
}

object PaymentType {
    const val FINE = "FINE"
    const val INSURANCE = "INSURANCE"
    const val TOLL = "TOLL"
    const val PARKING = "PARKING"
    const val PLATE = "PLATE"
    const val TOP_UP = "TOP_UP"
}

@Entity(tableName = "users", indices = [Index(value = ["phone"], unique = true)])
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val passwordHash: String,
    val balance: Long = 0,
)

@Entity(
    tableName = "cars",
    indices = [Index(value = ["userId"]), Index(value = ["plate"], unique = true)],
)
data class CarEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val plate: String,
    val brand: String,
    val sts: String,
    val model: String = "",
    val year: String = "",
    val vin: String = "",
    val photo: String = "",
)

@Entity(tableName = "fines", indices = [Index(value = ["carId"])])
data class FineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long,
    val description: String,
    val amount: Int,
    val date: Long,
    val isPaid: Boolean = false,
)

@Entity(tableName = "insurances", indices = [Index(value = ["carId"], unique = true)])
data class InsuranceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long,
    val company: String,
    val price: Int,
    val validUntil: Long,
)

@Entity(tableName = "payments", indices = [Index(value = ["userId"])])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val type: String,
    val title: String,
    val amount: Long,
    val method: String,
    val carId: Long = 0,
    val date: Long,
)

@Entity(tableName = "plate_orders", indices = [Index(value = ["userId"])])
data class PlateOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val plate: String,
    val region: String,
    val price: Int,
    val date: Long,
)