package com.example.autopay.ui

import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.*
import androidx.lifecycle.*
import androidx.navigation.fragment.findNavController
import androidx.viewbinding.ViewBinding
import com.example.autopay.R
import com.example.autopay.data.*
import com.example.autopay.databinding.*
import kotlinx.coroutines.*
import java.text.*
import java.util.*

const val DAY = 86400000L
fun money(value: Long) = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("ru-RU"))
    .format(value.toBigDecimal().movePointLeft(2))
fun date(time: Long) = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.ROOT).format(Date(time))
fun CarEntity.title() = listOf(brand, model, year, plate).filter { it.isNotBlank() }.joinToString(" · ")

abstract class Screen<B : ViewBinding>(
    private val inflate: (LayoutInflater, ViewGroup?, Boolean) -> B
) : Fragment() {
    private var _binding: B? = null
    val binding get() = requireNotNull(_binding)
    val vm by activityViewModels<CarViewModel>()
    val data get() = requireNotNull(vm.state.value)
    val uid get() = requireNotNull(data.user).id
    val forms = Forms(this)
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = inflate(inflater, container, false)
        return binding.root
    }
    override fun onViewCreated(view: View, state: Bundle?) {
        setup()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { if (it != null) render(it) }
            }
        }
    }
    open fun setup() {}
    abstract fun render(d: Dashboard)
    fun go(id: Int, car: Long = 0) = findNavController().navigate(id, Bundle().apply { putLong("carId", car) })
    fun LinearLayout.button(text: String, click: (Button) -> Unit): Button {
        val b = ActionBinding.inflate(layoutInflater, this, true).root
        b.text = text
        b.setOnClickListener { click(b) }
        return b
    }
    fun LinearLayout.line(text: String) = LineBinding.inflate(layoutInflater, this, true).root.apply { this.text = text }
    fun LinearLayout.hero(text: String) = HeroBinding.inflate(layoutInflater, this, true).root.apply { this.text = text }
    fun LinearLayout.card(title: String, detail: String, photo: String = ""): LinearLayout {
        val row = ItemCarBinding.inflate(layoutInflater, this, true)
        row.textPlate.text = title
        row.textBrand.text = detail
        if (photo.isNotBlank()) {
            row.photo.visibility = View.VISIBLE
            row.photo.setImageURI(android.net.Uri.parse(photo))
        }
        return row.actions
    }
    fun LinearLayout.history(entries: List<PaymentEntity>) {
        line(getString(R.string.history))
        if (entries.isEmpty()) line(getString(R.string.empty))
        entries.forEach {
            card(money(it.amount), getString(R.string.entry, it.title, date(it.date)))
        }
    }
    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
