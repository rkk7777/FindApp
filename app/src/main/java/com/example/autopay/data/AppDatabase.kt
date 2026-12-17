package com.example.autopay.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver

@Database(
    entities = [
        Service::class,
        UserEntity::class,
        CarEntity::class,
        FineEntity::class,
        InsuranceEntity::class,
        PaymentEntity::class,
        PlateOrderEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun ledger(): Ledger
    abstract fun userDao(): UserDao
    abstract fun carDao(): CarDao
    abstract fun fineDao(): FineDao
    abstract fun insuranceDao(): InsuranceDao
    abstract fun paymentDao(): PaymentDao
    abstract fun plateOrderDao(): PlateOrderDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder<AppDatabase>(
                    context.applicationContext,
                    "autopay.db",
                )
                    .addMigrations(upgrade)
                    .setDriver(AndroidSQLiteDriver())
                    .build()
                    .also { instance = it }
            }
    }
}