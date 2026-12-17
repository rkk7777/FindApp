package com.example.autopay.ui

import android.content.Intent
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import com.example.autopay.AuthorActivity
import com.example.autopay.R
import com.example.autopay.databinding.*

class ProfileFragment : Screen<FragmentProfileBinding>(FragmentProfileBinding::inflate) {
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        android.widget.Toast.makeText(requireContext(), if (allowed) R.string.enabled else R.string.allow_hint,
            android.widget.Toast.LENGTH_LONG).show()
    }
    override fun setup() {
        binding.admin.setOnClickListener { go(R.id.adminFragment) }
    }
    override fun render(d: Dashboard): Unit = with(binding.content) {
        removeAllViews()
        val user = d.user ?: return@with
        val phone = user.phone.takeUnless { it == "demo" } ?: getString(R.string.no_phone)
        card(user.name, getString(R.string.contact, phone)).apply {
            button(getString(R.string.personal)) { forms.personal(user) }
        }
        hero(getString(R.string.balance, money(user.balance)))
        button(getString(R.string.deposit)) { forms.deposit() }
        button(getString(R.string.parking)) { go(R.id.parkingFragment) }
        if (Build.VERSION.SDK_INT >= 33) button(getString(R.string.notifications)) {
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        button(getString(R.string.author)) { startActivity(Intent(context, AuthorActivity::class.java)) }
        history(d.history)
    }
}

class AdminFragment : Screen<FragmentServicesBinding>(FragmentServicesBinding::inflate) {
    override fun render(d: Dashboard): Unit = with(binding.content) {
        removeAllViews()
        binding.carFilter.visibility = android.view.View.GONE
        binding.title.setText(R.string.admin)
        line(getString(R.string.admin_help))
        if (d.cars.isEmpty()) {
            line(getString(R.string.add_hint))
            button(getString(R.string.nav_garage)) { go(R.id.garageFragment) }
        } else {
            val names = resources.getStringArray(R.array.kinds)
            with(com.example.autopay.data.PaymentType) {
                listOf(FINE, INSURANCE, PARKING, TOLL).forEachIndexed { index, kind ->
                    button(names[index]) { forms.service(kind, 0) }
                }
            }
        }
        button(getString(R.string.back)) { requireActivity().onBackPressedDispatcher.onBackPressed() }
        Unit
    }
}
