package com.example.autopay.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.autopay.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

data class Dashboard(val user: UserEntity?, val cars: List<CarEntity> = emptyList(),
    val bills: List<Service> = emptyList(), val history: List<PaymentEntity> = emptyList())

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CarViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.getInstance(app)
    val ledger = db.ledger()
    val garage = CarRepository(db.carDao())
    val state = ledger.account().flatMapLatest { user ->
        if (user == null) flowOf(Dashboard(null))
        else combine(garage.getCars(user.id), ledger.services(user.id), db.paymentDao().observeByUser(user.id)) {
            cars, bills, history -> Dashboard(user, cars, bills, history)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val messages = kotlinx.coroutines.channels.Channel<Pair<Outcome, String>>(16)
    val events = messages.receiveAsFlow()
    private var busy = false
    fun runAction(message: String = "", action: suspend Ledger.() -> Outcome) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                messages.send(ledger.action() to message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("FindApp", "Database operation failed", e)
                messages.send(Outcome.INVALID to "")
            } finally {
                busy = false
            }
        }
    }
}
