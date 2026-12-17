package com.example.autopay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.*
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.view.*
import androidx.lifecycle.*
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import androidx.navigation.navOptions
import com.example.autopay.data.Outcome
import com.example.autopay.databinding.*
import com.example.autopay.ui.CarViewModel
import kotlinx.coroutines.launch

fun android.view.View.fitBars() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        WindowInsetsCompat.CONSUMED
    }
}

class MainActivity : AppCompatActivity() {
    private val vm by viewModels<CarViewModel>()
    private var _binding: ActivityMainBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        _binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.fitBars()
        val host = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val nav = host.navController
        binding.bottomNav.setupWithNavController(nav)
        // Keep Home as the single root, even after shortcuts to services or a car.
        binding.bottomNav.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.homeFragment) {
                if (nav.currentDestination?.id != R.id.homeFragment) {
                    nav.popBackStack(R.id.homeFragment, false)
                }
            } else {
                nav.navigate(item.itemId, null, navOptions {
                    popUpTo(R.id.homeFragment) { inclusive = false }
                    launchSingleTop = true
                })
            }
            nav.currentDestination?.id == item.itemId
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vm.state.collect { state ->
                        binding.bottomNav.isVisible = state?.user != null
                        if (state != null) ReminderReceiver.schedule(applicationContext, state.bills)
                    }
                }
                launch {
                    vm.events.collect { (result, message) ->
                        val text = when (result) {
                            Outcome.INVALID -> getString(R.string.invalid)
                            Outcome.LOW -> getString(R.string.low)
                            Outcome.DUPLICATE -> getString(R.string.duplicate)
                            Outcome.SUCCESS -> message.ifEmpty { getString(R.string.saved) }
                        }
                        Toast.makeText(this@MainActivity, text, Toast.LENGTH_SHORT).show()
                        if (result == Outcome.SUCCESS && message.isNotEmpty()) notifyPayment(text)
                    }
                }
            }
        }
    }

    private fun notifyPayment(text: String) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel("wallet", getString(R.string.wallet), NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(System.currentTimeMillis().toInt(), NotificationCompat.Builder(this, "wallet")
            .setContentTitle(getString(R.string.demo)).setContentText(text)
            .setSmallIcon(R.drawable.ic_wallet).setAutoCancel(true).build())
    }

    override fun onDestroy() {
        _binding = null
        super.onDestroy()
    }
}

class AuthorActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val binding = ActivityAuthorBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.fitBars()
        binding.back.setOnClickListener { finish() }
    }
}
