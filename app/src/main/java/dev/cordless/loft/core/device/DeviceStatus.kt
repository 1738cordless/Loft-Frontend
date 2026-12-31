package dev.cordless.loft.core.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Clock, battery and Wi-Fi, kept fresh by system broadcasts instead of polling. */
class DeviceStatus(private val context: Context) {
    var time by mutableStateOf(readTime())
        private set
    var date by mutableStateOf(readDate())
        private set
    var batteryPercent by mutableStateOf(100)
        private set
    var isCharging by mutableStateOf(false)
        private set
    /** From 0 without Wi-Fi to 3 with a strong signal. */
    var wifiSignal by mutableIntStateOf(0)
        private set

    init {
        val clock = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                time = readTime()
                date = readDate()
            }
        }
        context.registerReceiver(
            clock,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
        )
        val battery = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = readBattery(intent)
        }
        context.registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::readBattery)

        context.getSystemService(ConnectivityManager::class.java).registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { if (wifiSignal == 0) wifiSignal = 3 }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    wifiSignal = signalOf(networkCapabilities.signalStrength)
                }

                override fun onLost(network: Network) { wifiSignal = 0 }
            },
        )
    }

    /** Called when Loft comes back on screen, in case a tick was missed while it slept. */
    fun refresh() {
        time = readTime()
        date = readDate()
    }

    private fun readBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) batteryPercent = level * 100 / scale
        isCharging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    private fun readTime(): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm a"
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    private fun readDate(): String {
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }
}

/** How many parts of the Wi-Fi icon are lit for a signal in dBm. A device that does not tell gets all of them. */
internal fun signalOf(dbm: Int): Int = when {
    dbm == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED || dbm >= -62 -> 3
    dbm >= -74 -> 2
    else -> 1
}
