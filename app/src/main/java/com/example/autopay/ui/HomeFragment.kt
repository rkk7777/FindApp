package com.example.autopay.ui

import android.content.Intent
import com.example.autopay.data.PaymentType
import com.example.autopay.AuthorActivity
import com.example.autopay.R
import com.example.autopay.databinding.FragmentHomeBinding

class HomeFragment : Screen<FragmentHomeBinding>(FragmentHomeBinding::inflate) {
    override fun setup() {
        binding.info.setOnClickListener { startActivity(Intent(requireContext(), AuthorActivity::class.java)) }
    }
    override fun render(d: Dashboard): Unit = with(binding.content) {
        removeAllViews()
        if (d.user == null) {
            hero(getString(R.string.welcome))
            line(getString(R.string.intro))
            button(getString(R.string.sample)) { forms.start(true) }
            button(getString(R.string.blank)) { forms.start(false) }
        } else {
            line(getString(R.string.greeting, d.user.name))
            val fines = d.bills.debt(PaymentType.FINE)
            val trips = d.bills.debt(PaymentType.TOLL)
            hero(getString(R.string.total_debt, money(fines + trips)))
            card(money(fines), getString(R.string.fine_debt)).apply {
                button(getString(R.string.nav_services)) { go(R.id.servicesFragment) }
            }
            card(money(trips), getString(R.string.road_debt)).apply {
                button(getString(R.string.trips)) { go(R.id.tripsFragment) }
            }
            val now = System.currentTimeMillis()
            d.bills.filter { it.paidAt != 0L && it.untilDate > now &&
                it.kind in setOf(PaymentType.INSURANCE, PaymentType.PARKING) }
                .minByOrNull { it.untilDate }?.let { bill ->
                    card(getString(R.string.recent), getString(R.string.deadline, bill.label, date(bill.untilDate)))
                }
            button(getString(R.string.parking)) { go(R.id.parkingFragment) }
        }
        Unit
    }
}
