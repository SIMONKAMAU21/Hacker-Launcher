package com.example.hackerlauncher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.net.wifi.WifiManager
import androidx.compose.runtime.snapshots.SnapshotStateList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
// 1. Hardware Battery Helper
fun getBatteryPercentage(context: Context): Int {
    val batteryStatus: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) (level * 100 / scale) else 0
}

// 2. Hardware Network Helper
fun getNetworkType(context: Context): String {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val activeNetwork = cm.activeNetwork ?: return "OFFLINE"
    val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return "UNKNOWN"

    return when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI CONNECTED"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR DATA ACTIVE"
        else -> "CONNECTED"
    }
}

fun getStorageData(): String {
    val path = Environment.getDataDirectory()
    val stat = StatFs(path.path)
    val blockSize = stat.blockSizeLong
    val availableBlocks = stat.availableBlocksLong
    val totalBlocks = stat.blockCountLong

    val freeGB = (availableBlocks * blockSize) / (1024 * 1024 * 1024)
    val totalGB = (totalBlocks * blockSize) / (1024 * 1024 * 1024)
    return "$freeGB GB / $totalGB GB FREE"
}

fun getRamData(context: Context): String {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memoryInfo)

    val availMemGB = memoryInfo.availMem / (1024 * 1024 * 1024)
    val totalMemGB = memoryInfo.totalMem / (1024 * 1024 * 1024)
    return "$availMemGB GB / $totalMemGB GB AVAIL"
}
fun getDeviceModelName(): String {
    return Build.MODEL.replace(" ", "_").lowercase()
}
fun getBatteryTemperature(context: Context): String {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val temp = intent?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    // Battery temperature is returned in tenths of a degree Celsius by Android
    return "${temp / 10.0}°C"
}


@SuppressLint("MissingPermission")
fun runWifiRadar(context: Context, logs: SnapshotStateList<String>, scope: CoroutineScope) {
    val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    logs.add("[+] INITIALIZING REAL AIRMON WIRELESS RADAR...")

    // Create a native broadcast hook receiver to intercept radio discovery events
    val wifiReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val success = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
            scope.launch {
                logs.add("==========================================================================")
                logs.add(String.format("%-18s %-5s %-10s %-20s", "BSSID (MAC)", "CH", "RSSI", "ESSID (NAME)"))
                logs.add("==========================================================================")

                val results = wifiManager.scanResults
                if (results.isEmpty()) {
                    logs.add("[-] RADAR SCAN COMPLETE: No visible Wi-Fi broadcasting hubs detected.")
                } else {
                    results.forEach { scanResult ->
                        // Convert frequency channels to numeric markers
                        val channel = when (scanResult.frequency) {
                            in 2412..2484 -> (scanResult.frequency - 2412) / 5 + 1
                            in 5170..5825 -> (scanResult.frequency - 5170) / 5 + 34
                            else -> 0
                        }
                        val ssid = if (scanResult.SSID.isEmpty()) "<HIDDEN NETWORK>" else scanResult.SSID
                        val logLine = String.format("%-18s %-5d %-10d %-20s", scanResult.BSSID, channel, scanResult.level, ssid)
                        logs.add(logLine)
                    }
                }
                logs.add("==========================================================================")
                context.unregisterReceiver(this as BroadcastReceiver?) // Clean up the system listener immediately
            }
        }
    }

    context.registerReceiver(wifiReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))

    // Force the hardware to broadcast an active hardware inquiry probe
    val startScanSuccess = wifiManager.startScan()
    if (!startScanSuccess) {
        logs.add("[ERR] Hardware throttling active. Displaying prior cached airwave nodes:")
        wifiReceiver.onReceive(context, Intent(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
    }
}


@SuppressLint("MissingPermission")
fun runBluetoothRadar(context: Context, logs: SnapshotStateList<String>, scope: CoroutineScope) {
    val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    val bluetoothAdapter = bluetoothManager.adapter

    if (bluetoothAdapter == null) {
        logs.add("[-] ERR: Local system configuration lacks a physical Bluetooth antenna.")
        return
    }
    if (!bluetoothAdapter.isEnabled) {
        logs.add("[-] ERR: Local peripheral radio interface offline. Enable Bluetooth in settings.")
        return
    }

    logs.add("[+] INITIATING HARDWARE BLUETOOTH LOW ENERGY SNIFFER...")
    logs.add("==========================================================================")
    logs.add(String.format("%-20s %-25s", "TARGET HARDWARE MAC", "DEVICE ALIAS/NAME"))
    logs.add("==========================================================================")

    val discoveredDevices = mutableSetOf<String>()

    val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    device?.let {
                        if (discoveredDevices.add(it.address)) {
                            scope.launch {
                                val name = it.name ?: "Unknown Peripheral Device"
                                logs.add(String.format("%-20s %-25s", it.address, name))
                            }
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    scope.launch {
                        logs.add("==========================================================================")
                        logs.add("[*] PASSIVE BLE BEACON MON SCAN COMPLETE.")
                    }
                    try { context.unregisterReceiver(this) } catch (e: Exception) {}
                }
            }
        }
    }

    val filter = IntentFilter().apply {
        addAction(BluetoothDevice.ACTION_FOUND)
        addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
    }
    context.registerReceiver(btReceiver, filter)

    // Command the phone's physical antenna to begin radio discovery
    bluetoothAdapter.startDiscovery()
}
