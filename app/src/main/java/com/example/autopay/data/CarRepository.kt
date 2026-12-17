package com.example.autopay.data

import kotlinx.coroutines.flow.Flow

class CarRepository(private val carDao: CarDao) {
    fun getCars(userId: Long): Flow<List<CarEntity>> {
        return carDao.observeByUser(userId)
    }

    fun getAllCars(): Flow<List<CarEntity>> {
        return carDao.getAllCars()
    }

    suspend fun addCar(car: CarEntity): Long {
        return carDao.insert(car)
    }

    suspend fun deleteCar(car: CarEntity) {
        carDao.delete(car)
    }
}