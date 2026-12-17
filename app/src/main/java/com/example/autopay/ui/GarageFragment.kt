package com.example.autopay.ui

import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.autopay.R
import com.example.autopay.databinding.FragmentGarageBinding

class GarageFragment : Screen<FragmentGarageBinding>(FragmentGarageBinding::inflate) {
    private var alphabetical = false
    override fun setup() {
        binding.title.setText(R.string.nav_garage)
        binding.search.isVisible = true
        binding.search.doAfterTextChanged { vm.state.value?.let { render(it) } }
    }
    override fun render(d: Dashboard): Unit = with(binding.content) {
        removeAllViews()
        button(getString(R.string.add_car)) { forms.car() }
        button(getString(if (alphabetical) R.string.newest else R.string.sort)) {
            alphabetical = !alphabetical
            render(d)
        }
        val query = binding.search.text.toString().trim()
        val cars = d.cars.filter { it.title().contains(query, true) ||
            com.example.autopay.data.normalizePlate(it.plate).contains(com.example.autopay.data.normalizePlate(query)) }
        if (cars.isEmpty()) line(getString(R.string.empty))
        (if (alphabetical) cars.sortedBy { it.brand.lowercase() } else cars).forEach { car ->
            val policies = d.bills.forCar(com.example.autopay.data.PaymentType.INSURANCE, car.id)
            card(car.plate, car.title(), car.photo).apply {
                if (policies.isEmpty()) line(getString(R.string.no_policy))
                policies.forEach { policy ->
                    val status = if (policy.paidAt == 0L) getString(R.string.policy_due, date(policy.untilDate))
                        else getString(R.string.validity, date(policy.untilDate), remaining(policy.untilDate, System.currentTimeMillis()))
                    line(getString(R.string.entry, policy.label, status))
                }
                button(getString(R.string.insurance)) { go(R.id.insuranceFragment, car.id) }
                button(getString(R.string.details)) { go(R.id.carDetailsFragment, car.id) }
            }
        }
    }
}
