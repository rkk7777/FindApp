package com.example.autopay.ui

import androidx.appcompat.app.AlertDialog
import androidx.navigation.fragment.findNavController
import com.example.autopay.R
import com.example.autopay.data.Outcome
import com.example.autopay.databinding.FragmentCarDetailsBinding

class CarDetailsFragment : Screen<FragmentCarDetailsBinding>(FragmentCarDetailsBinding::inflate) {
    override fun render(d: Dashboard): Unit = with(binding.content) {
        removeAllViews()
        binding.title.setText(R.string.details)
        button(getString(R.string.back)) { findNavController().popBackStack() }
        val car = d.cars.find { it.id == arguments?.getLong("carId") } ?: return@with
        card(car.plate, getString(R.string.car_info, car.title(), car.vin, car.sts), car.photo)
        button(getString(R.string.edit)) { forms.car(car) }
        button(getString(R.string.insurance)) { go(R.id.insuranceFragment, car.id) }
        button(getString(R.string.trips)) { go(R.id.tripsFragment, car.id) }
        button(getString(R.string.nav_services)) { go(R.id.servicesFragment, car.id) }
        button(getString(R.string.delete)) {
            AlertDialog.Builder(context).setMessage(R.string.warning).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    vm.runAction { remove(car.id); Outcome.SUCCESS }
                    findNavController().popBackStack()
                }.show()
        }
        history(d.history.filter { it.carId == car.id })
    }
}
