package com.example.autopay.ui

import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import android.text.InputType
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.example.autopay.R
import com.example.autopay.data.*
import com.example.autopay.databinding.*
import kotlinx.coroutines.*
import java.io.File
import java.util.*

class Forms(private val page: Screen<*>) {
    private val context get() = page.requireContext()
    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun list(id: Int) = context.resources.getStringArray(id).toList()
    private var photo = ""
    private var photoButton: Button? = null
    private val picker = page.registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        val app = context.applicationContext
        page.viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    options.inJustDecodeBounds = false
                    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 1024)
                        options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
                    val image = app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    val file = File.createTempFile("car", ".jpg", app.filesDir)
                    file.outputStream().use { check(requireNotNull(image).compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)) }
                    android.net.Uri.fromFile(file).toString()
                }.getOrNull()
            }
            if (result != null) photo = result
            photoButton?.setText(if (result != null) R.string.chosen else R.string.photo_error)
        }
    }

    private inner class Form(title: Int) {
        val ui = DialogAddCarBinding.inflate(page.layoutInflater)
        val dialog = AlertDialog.Builder(context).setTitle(title).setView(ui.root)
            .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.confirm, null).create()
        fun field(hint: Int, value: String = "", numeric: Boolean = false) =
            FieldBinding.inflate(page.layoutInflater, ui.fields, true).root.apply {
                setHint(hint)
                if (numeric) inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                setText(value)
            }
        fun suggestion(hint: Int, initial: String, options: () -> List<String>) =
            SuggestionBinding.inflate(page.layoutInflater, ui.fields, true).root.apply {
                setHint(hint)
                setText(initial, false)
                fun offer() {
                    setAdapter(ArrayAdapter(context, android.R.layout.simple_dropdown_item_1line, options()))
                    showDropDown()
                }
                setOnClickListener { offer() }
                setOnFocusChangeListener { _, focused -> if (focused && isShown) offer() }
            }
        fun choice(label: Int, values: List<String>, current: String = ""): Spinner {
            LineBinding.inflate(page.layoutInflater, ui.fields, true).root.setText(label)
            return ChoiceBinding.inflate(page.layoutInflater, ui.fields, true).root.apply {
                adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, values)
                setSelection(values.indexOf(current).coerceAtLeast(0))
            }
        }
        fun button(label: String, click: (Button) -> Unit) = with(page) { ui.fields.button(label, click) }
        fun show(save: () -> Boolean) {
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (save()) dialog.dismiss() else Toast.makeText(context, R.string.invalid, Toast.LENGTH_LONG).show()
            }
        }
    }
    private fun EditText.value() = text.toString().trim()

    fun start(sample: Boolean) = with(Form(R.string.create)) {
        val name = field(R.string.name, if (sample) s(R.string.student) else "")
        val car = if (sample) CarEntity(userId = 0, plate = s(R.string.demo_plate), brand = s(R.string.demo_brand), model = s(R.string.demo_model),
            year = s(R.string.demo_year), vin = s(R.string.demo_vin), sts = s(R.string.demo_sts)) else null
        val labels = listOf(list(R.array.fines).first(), list(R.array.roads).first(), s(R.string.deposit))
        show {
            val text = name.value()
            if (text.isEmpty()) return@show false
            page.vm.runAction { start(text, car, labels); Outcome.SUCCESS }
            true
        }
    }

    fun personal(user: UserEntity) = with(Form(R.string.personal)) {
        val name = field(R.string.name, user.name)
        val phone = field(R.string.phone_hint, user.phone.takeUnless { it == "demo" }.orEmpty())
        phone.inputType = InputType.TYPE_CLASS_PHONE
        show {
            val fullName = name.value()
            val tel = phone.value().ifBlank { "demo" }
            if (fullName.isBlank()) return@show false
            page.vm.runAction {
                updateProfile(user.id, fullName, tel)
                Outcome.SUCCESS
            }
            true
        }
    }

    fun deposit() = with(Form(R.string.deposit)) {
        val amount = field(R.string.cost, numeric = true)
        val title = s(R.string.deposit)
        show {
            val sum = kopecks(amount.value()) ?: return@show false
            val uid = page.uid
            page.vm.runAction(s(R.string.operation, title, money(sum))) { topUp(uid, sum, title) }
            true
        }
    }

    fun car(old: CarEntity? = null) = with(Form(if (old == null) R.string.add_car else R.string.edit)) {
        val catalog = list(R.array.catalog).map { it.split('|') }
        val brand = suggestion(R.string.brand, old?.brand.orEmpty()) { catalog.map { it.first() } }
        val model = suggestion(R.string.model, old?.model.orEmpty()) {
            catalog.firstOrNull { it.first().equals(brand.value(), true) }?.drop(1).orEmpty()
        }
        val year = choice(R.string.year, (Calendar.getInstance().get(Calendar.YEAR) downTo 1900).map { it.toString() }, old?.year.orEmpty())
        val plate = field(R.string.plate, old?.plate.orEmpty()).apply {
            filters = arrayOf(android.text.InputFilter { source, start, end, _, _, _ ->
                val raw = source.subSequence(start, end).toString()
                normalizePlate(raw).takeIf { it != raw }
            })
        }
        val vin = field(R.string.vin, old?.vin.orEmpty())
        val sts = field(R.string.sts, old?.sts.orEmpty())
        photo = old?.photo.orEmpty()
        photoButton = button(s(R.string.photo)) { picker.launch("image/*") }
        dialog.setOnDismissListener { photoButton = null }
        show {
            val number = normalizePlate(plate.value())
            val code = vin.value().uppercase()
            if ((!validPlate(number) && number != old?.plate) || page.data.cars.any { it.id != old?.id && normalizePlate(it.plate) == number }) {
                plate.error = s(R.string.bad_plate)
                plate.requestFocus()
                return@show false
            }
            if (code.isNotEmpty() && !Regex("[A-HJ-NPR-Z0-9]{17}").matches(code)) {
                vin.error = s(R.string.vin)
                vin.requestFocus()
                return@show false
            }
            if (brand.value().isBlank() || model.value().isBlank()) return@show false
            val value = CarEntity(old?.id ?: 0, page.uid, number, brand.value(), sts.value(),
                model.value(), year.selectedItem.toString(), code, photo)
            page.vm.runAction {
                if (old == null) page.vm.garage.addCar(value) else edit(value)
                Outcome.SUCCESS
            }
            true
        }
    }

    fun service(kind: String, selected: Long) = with(Form(R.string.new_service)) {
        val cars = page.data.cars
        if (cars.isEmpty()) return@with
        val car = choice(R.string.car, cars.map { it.title() }, cars.find { it.id == selected }?.title().orEmpty())
        val fine = kind == PaymentType.FINE
        val policy = kind == PaymentType.INSURANCE
        val parking = kind == PaymentType.PARKING
        val options = when (kind) {
            PaymentType.FINE -> R.array.fines
            PaymentType.INSURANCE -> R.array.policies
            PaymentType.PARKING -> R.array.lots
            else -> R.array.roads
        }
        val type = choice(R.string.variant, list(options))
        val company = if (policy) choice(R.string.company, list(R.array.companies)) else null
        val number = if (policy) field(R.string.policy_no) else null
        val amount = if (fine || policy) field(R.string.cost, numeric = true) else null
        val days = if (policy) field(R.string.days, "365", true) else null
        val hours = if (parking) choice(R.string.hours, (1..24).map { it.toString() }) else null
        val calendar = Calendar.getInstance()
        if (fine) button(s(R.string.violation_date, date(calendar.timeInMillis))) { b ->
            DatePickerDialog(context, { _, y, m, d ->
                calendar.set(y, m, d)
                b.text = s(R.string.violation_date, date(calendar.timeInMillis))
            }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))
                .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
        }
        show {
            val vehicle = cars[car.selectedItemPosition]
            val now = System.currentTimeMillis()
            val duration = when {
                parking -> (hours!!.selectedItemPosition + 1) * 3600000L
                policy -> (days!!.value().toIntOrNull()?.takeIf { it in 1..3650 } ?: return@show false) * DAY
                else -> 0L
            }
            val price = when {
                parking -> listOf(8000L, 12000L, 18000L)[type.selectedItemPosition] * (hours!!.selectedItemPosition + 1)
                amount != null -> kopecks(amount.value()) ?: return@show false
                else -> listOf(32000L, 55000L, 90000L)[type.selectedItemPosition]
            }
            if (policy && number!!.value().isEmpty()) return@show false
            val label = listOfNotNull(type.selectedItem, company?.selectedItem, number?.value()).joinToString(s(R.string.separator))
            val bill = Service(carId = vehicle.id, kind = kind, label = label, cost = price,
                period = duration, created = if (fine) calendar.timeInMillis else now, untilDate = now + duration)
            if (parking) {
                val title = s(R.string.entry, vehicle.plate, label)
                AlertDialog.Builder(context).setMessage(s(R.string.park_confirm, money(price), date(bill.untilDate)))
                    .setPositiveButton(R.string.start) { _, _ ->
                        page.vm.runAction(s(R.string.operation, title, money(-price))) { park(vehicle.userId, bill, title) }
                    }.setNegativeButton(R.string.cancel, null).show()
            } else page.vm.runAction { add(bill); Outcome.SUCCESS }
            true
        }
    }
}
