package com.example.autopay.ui

import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.autopay.R
import com.example.autopay.data.*
import com.example.autopay.databinding.FragmentServicesBinding
import kotlinx.coroutines.*

fun remaining(end: Long, now: Long) = ((end - now).coerceAtLeast(0) + DAY - 1) / DAY

fun List<Service>.forCar(kind: String, carId: Long = 0L) =
    filter { it.kind == kind && (carId == 0L || it.carId == carId) }

fun List<Service>.debt(kind: String) = forCar(kind).filter { it.paidAt == 0L }.sumOf { it.cost }

class ServicesFragment : BillsScreen(PaymentType.FINE, R.string.nav_services)
class TripsFragment : BillsScreen(PaymentType.TOLL, R.string.trips)
class InsuranceFragment : BillsScreen(PaymentType.INSURANCE, R.string.insurance)
class ParkingFragment : BillsScreen(PaymentType.PARKING, R.string.parking)

abstract class BillsScreen(private val kind: String, private val titleId: Int) :
    Screen<FragmentServicesBinding>(FragmentServicesBinding::inflate) {
    private var pending = false
    private var selectedId = 0L
    private var choices = emptyList<CarEntity>()
    private val isDebt get() = kind == PaymentType.FINE || kind == PaymentType.TOLL

    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        selectedId = state?.getLong("selected") ?: arguments?.getLong("carId") ?: 0L
        pending = state?.getBoolean("pending") ?: false
    }

    override fun onSaveInstanceState(outState: android.os.Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("selected", selectedId)
        outState.putBoolean("pending", pending)
    }

    private fun confirmCharge(title: String, cost: Long, charge: () -> Unit) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setMessage(getString(R.string.approval, title, money(cost)))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.payment_ok) { _, _ -> charge() }.show()
    }

    override fun setup() {
        binding.title.setText(titleId)
        binding.search.isVisible = isDebt
        binding.search.setHint(R.string.find_bill)
        binding.carFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>) = Unit
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                val next = choices.getOrNull(position - 1)?.id ?: 0L
                if (next != selectedId) {
                    selectedId = next
                    vm.state.value?.let { render(it) }
                }
            }
        }
        binding.search.doAfterTextChanged { vm.state.value?.let { render(it) } }
        viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                delay(30000)
                vm.state.value?.let { render(it) }
            }
        }
    }
    override fun render(d: Dashboard): Unit = with(binding.content) {
        removeAllViews()
        binding.carFilter.isVisible = d.cars.isNotEmpty()
        if (d.cars.isEmpty()) {
            line(getString(R.string.add_hint))
            button(getString(R.string.nav_garage)) { go(R.id.garageFragment) }
            return@with
        }
        if (choices != d.cars || binding.carFilter.adapter == null) {
            choices = d.cars
            val index = choices.indexOfFirst { it.id == selectedId } + 1
            if (index == 0) selectedId = 0
            val labels = listOf(getString(R.string.all_cars)) + choices.map { it.title() }
            binding.carFilter.adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, labels)
            binding.carFilter.setSelection(index)
        }
        val bills = d.bills.forCar(kind, selectedId)
        if (isDebt) {
            hero(getString(R.string.due_sum, money(bills.debt(kind))))
            val toggle = button(getString(if (pending) R.string.all else R.string.to_pay)) {
                pending = !pending
                render(d)
            }
            if (pending) toggle.setTextColor(context.getColor(R.color.filter_active))
        } else {
            button(getString(R.string.back)) { requireActivity().onBackPressedDispatcher.onBackPressed() }
            if (kind == PaymentType.INSURANCE) {
                button(getString(R.string.add_policy)) { forms.service(kind, selectedId) }
            }
        }
        val query = binding.search.text.toString().trim()
        val now = System.currentTimeMillis()
        val items = bills.filter { bill ->
            val plate = d.cars.find { it.id == bill.carId }?.plate.orEmpty()
            (!pending || bill.paidAt == 0L) &&
                (bill.label.contains(query, true) || normalizePlate(plate).contains(normalizePlate(query)))
        }
        if (items.isEmpty()) line(getString(when {
            bills.isNotEmpty() -> R.string.empty
            kind == PaymentType.INSURANCE -> R.string.no_policy
            else -> R.string.empty_admin
        }))
        items.forEach { bill ->
            val vehicle = d.cars.firstOrNull { it.id == bill.carId } ?: return@forEach
            val parking = bill.kind == PaymentType.PARKING
            val insurance = bill.kind == PaymentType.INSURANCE
            val paid = bill.paidAt != 0L
            val status = when {
                !paid && bill.kind == PaymentType.FINE && now > bill.created + 60 * DAY -> getString(R.string.overdue)
                !paid && insurance -> getString(R.string.policy_due, date(bill.untilDate))
                !paid -> getString(R.string.waiting)
                parking && bill.untilDate <= now -> getString(R.string.finished)
                parking -> getString(R.string.active, date(bill.untilDate))
                insurance && bill.untilDate <= now -> getString(R.string.expired, date(bill.untilDate))
                insurance -> getString(R.string.validity, date(bill.untilDate), remaining(bill.untilDate, now))
                else -> getString(R.string.paid)
            }
            val title = getString(R.string.entry, vehicle.plate, bill.label)
            val info = getString(R.string.bill, title, date(bill.created), status)
            val actions = card(money(bill.cost), info)
            if (!paid) actions.button(getString(R.string.pay, money(bill.cost))) {
                confirmCharge(title, bill.cost) {
                    vm.runAction(getString(R.string.operation, title, money(-bill.cost))) {
                        pay(vehicle.userId, bill.id, title)
                    }
                }
            }
            if (paid && (insurance || parking && bill.untilDate > now)) {
                val duration = if (parking) bill.period else 365 * DAY
                val period = if (parking) getString(R.string.hour_count, duration / 3600000) else getString(R.string.one_year)
                actions.button(getString(R.string.renew, period, money(bill.cost))) {
                    val operation = getString(R.string.extension, title)
                    confirmCharge(operation, bill.cost) {
                        vm.runAction(getString(R.string.operation, operation, money(-bill.cost))) {
                            extend(vehicle.userId, bill, duration, operation)
                        }
                    }
                }
                if (parking) actions.button(getString(R.string.finish)) {
                    vm.runAction { extend(vehicle.userId, bill, 0, title) }
                }
            }
        }
    }
}
