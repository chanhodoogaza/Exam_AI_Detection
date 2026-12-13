package kr.examguard.radio

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.location.LocationManagerCompat

/**
 * Receive-only radio scanning with the phone's own Bluetooth and Wi-Fi.
 * Never connects to, pairs with or transmits to another device.
 * All callbacks arrive on the main thread.
 */
@SuppressLint("MissingPermission")
class ScanEngine(
    private val ctx: Context,
    private val onBle: (ScanResult) -> Unit,
    private val onWifi: (List<android.net.wifi.ScanResult>) -> Unit,
    private val onClassic: (BluetoothDevice, Int, BluetoothClass?) -> Unit,
) {
    private val btManager = ctx.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = btManager?.adapter
    private val wifi = ctx.applicationContext.getSystemService(WifiManager::class.java)
    private val location = ctx.getSystemService(LocationManager::class.java)

    var bleRunning = false; private set
    var bleError = 0; private set
    private var bleStartedAt = 0L
    private var bleAttemptAt = 0L
    private var receiversOn = false

    /** Consecutive refused Wi-Fi scan requests: Android's scan throttling is the usual reason. */
    private var wifiRefused = 0
    var wifiResultsAt = 0L; private set
    val wifiThrottled: Boolean get() = wifiRefused >= 2

    val bluetoothOn: Boolean get() = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
    val wifiOn: Boolean get() = runCatching { wifi?.isWifiEnabled == true || wifi?.isScanAlwaysAvailable == true }.getOrDefault(false)
    val locationOn: Boolean get() = location?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false
    val hasBle: Boolean get() = adapter?.bluetoothLeScanner != null

    private val bleCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = onBle(result)
        override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(onBle)
        override fun onScanFailed(errorCode: Int) {
            bleRunning = false
            bleError = errorCode
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                WifiManager.SCAN_RESULTS_AVAILABLE_ACTION -> {
                    wifiResultsAt = System.currentTimeMillis()
                    val list = runCatching { wifi?.scanResults }.getOrNull().orEmpty()
                    onWifi(list)
                }
                BluetoothDevice.ACTION_FOUND -> {
                    val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    val cls = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_CLASS, BluetoothClass::class.java)
                    if (rssi != Short.MIN_VALUE.toInt()) onClassic(device, rssi, cls)
                }
            }
        }
    }

    fun start() {
        if (!receiversOn) {
            val f = IntentFilter().apply {
                addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
                addAction(BluetoothDevice.ACTION_FOUND)
            }
            ContextCompat.registerReceiver(ctx, receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiversOn = true
        }
        startBle()
    }

    fun stop() {
        stopBle()
        runCatching { if (adapter?.isDiscovering == true) adapter?.cancelDiscovery() }
        if (receiversOn) {
            runCatching { ctx.unregisterReceiver(receiver) }
            receiversOn = false
        }
    }

    fun startBle() {
        if (bleRunning) return
        // Android ignores an app that starts scans more than 5 times in 30 s, so retries are spaced out.
        val now = System.currentTimeMillis()
        if (now - bleAttemptAt < 8_000) return
        bleAttemptAt = now
        val scanner = runCatching { adapter?.bluetoothLeScanner }.getOrNull() ?: return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0)
            .apply {
                if (runCatching { adapter?.isLeExtendedAdvertisingSupported == true }.getOrDefault(false)) {
                    setLegacy(false)
                    setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
                }
            }
            .build()
        runCatching {
            scanner.startScan(null, settings, bleCallback)
            bleRunning = true
            bleError = 0
            bleStartedAt = System.currentTimeMillis()
        }
    }

    fun stopBle() {
        runCatching { adapter?.bluetoothLeScanner?.stopScan(bleCallback) }
        bleRunning = false
        bleAttemptAt = 0L
    }

    /** Android quietly downgrades a scan that runs for half an hour; restart well before that. */
    fun maintain(now: Long) {
        // Turning Bluetooth off ends the scan without a callback.
        if (bleRunning && !bluetoothOn) bleRunning = false
        if (bleRunning && now - bleStartedAt > 10 * 60_000L) {
            stopBle()
            startBle()
        }
    }

    @Suppress("DEPRECATION")
    fun requestWifiScan() {
        val ok = runCatching { wifi?.startScan() == true }.getOrDefault(false)
        wifiRefused = if (ok) 0 else wifiRefused + 1
    }

    fun startDiscovery() {
        runCatching {
            val a = adapter ?: return
            if (!a.isDiscovering) a.startDiscovery()
        }
    }
}
