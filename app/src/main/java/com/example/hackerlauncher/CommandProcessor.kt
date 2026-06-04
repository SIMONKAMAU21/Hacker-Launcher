package com.example.hackerlauncher

import android.content.Context
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun processTerminalCommand(
    input: String,
    appsCache: List<AppInfo>,
    context: Context,
    logs: SnapshotStateList<String>,
    scope: kotlinx.coroutines.CoroutineScope, // <--- Add this parameter here
    onColorChanged: (Color) -> Unit
) {
    val cleanInput = input.trim().lowercase()
    if (cleanInput.isEmpty()) return

    val parts = cleanInput.split(" ", limit = 2)
    val command = parts[0]

    // 1. Priority: System Commands (prevent category collisions like 'th' or 'sys')
    val systemCommands = listOf("h", "cls", "news", "sys", "th", "ls","wifi","bt")
    if (systemCommands.contains(command)) {
        when (command) {
            "h" -> {
                logs.add("Commands: 'h' (help), 'sys' (system), 'ls' (list), 'cls' (clear), 'th [r/gr/bl/d]'")
                logs.add("Categories: 'c' (comms), 's' (web), 'm' (media), 't' (tools)")
            }
            "cls" -> logs.clear()
            "wifi" ->{
                runWifiRadar(context,logs, scope)
            }
            "bt" ->{
                runBluetoothRadar(context,logs,scope)
            }
            "news" -> {
                logs.add("Establishing secure handshake with external news feed...")
                CoroutineScope(Dispatchers.IO).launch {
                    val newsFeed = fetchLiveTechNews()
                    withContext(Dispatchers.Main) {
                        logs.add("--- SECURE NETWORK BROADCAST ---")
                        newsFeed.forEach { headline ->
                            streamTerminalOutput(headline, logs, delayMillis = 10)
                        }
                    }
                }
            }
            "sysr" -> {
                val battery = getBatteryPercentage(context)
                val network = getNetworkType(context)
                val storage = getStorageData()
                val ram = getRamData(context)
                val hostName = getDeviceModelName()
                val dashboard = """
                    --------------------------------------------
      SYSTEM DIAGNOSTICS NODE: $hostName
                    --------------------------------------------
      [BATTERY POWER] : $battery%
      [NETWORK LINK]  : $network
      [HARD DRIVE]    : $storage
      [SYSTEM RAM]    : $ram
                    --------------------------------------------
      STATUS          : CORE OPERATIONAL
                    --------------------------------------------
                """.trimIndent()
                MainScope().launch {
                    dashboard.split("\n").forEach { line ->
                        streamTerminalOutput(line, logs, delayMillis = 8)
                    }
                }
            }
            "th" -> {
                if (parts.size < 2) {
                    logs.add("Error: Specify a color hotkey. Try 'th r', 'th gr', 'th bl', or 'th d'")
                } else {
                    when (parts[1].trim()) {
                        "r" -> {
                            onColorChanged(Color.Red)
                            logs.add("Theme modified: Red alert mode activated.")
                        }
                        "gr" -> {
                            onColorChanged(Color.Green)
                            logs.add("Theme modified: Classic matrix green.")
                        }
                        "bl" -> {
                            onColorChanged(Color.Blue)
                            logs.add("Theme modified: Cyber blue enabled.")
                        }
                        "d" -> {
                            onColorChanged(Color.Green)
                            logs.add("Theme modified: Cyber green enabled.")
                        }
                        else -> logs.add("Error: Unknown color '${parts[1]}'")
                    }
                }
            }
            "ls" -> {
                logs.add("--- Cached Apps ---")
                appsCache.forEach { logs.add("-> ${it.label}") }
            }
            "sys" -> {
                logs.add("               .-\"\"\"-.       [ SYSTEM METRICS ENGINE ]")
                logs.add("              /  _   _  \\     -------------------------")
                logs.add("             |  (o) (o)  |    HOST: root@${getDeviceModelName()}")
                logs.add("             |   _\\ /_   |    OS: Android ${android.os.Build.VERSION.RELEASE}")
                logs.add("              \\  '---'  /     KERNEL: ${System.getProperty("os.version")}")
                logs.add("               '-...-'        MEMORY: ${getStorageData()}")
                logs.add("                              UPTIME: ${android.os.SystemClock.elapsedRealtime() / 60000} mins")
                logs.add("                              BATTERY: ${getBatteryPercentage(context)}%")
            }
        }
        return
    }

    // 2. Secondary: Category Shortcuts (c, s, m, t)
    val categories = mapOf(
        "c" to listOf("whatsapp", "messenger", "telegram", "slack", "discord", "signal", "gmail", "mail", "wechat", "viber", "teams", "zoom", "skype"),
        "s" to listOf("chrome", "firefox", "browser", "safari", "opera", "edge"),
        "m" to listOf("spotify", "music", "youtube", "vlc", "netflix", "prime video", "hulu", "disney"),
        "t" to listOf("termux", "terminal", "shell", "cmd")
    )

    val categoryKey = cleanInput[0].toString()
    if (categories.containsKey(categoryKey)) {
        val keywords = categories[categoryKey]!!
        val subQuery = if (cleanInput.length > 1) cleanInput.substring(1) else ""

        val matches = appsCache.filter { app ->
            val label = app.label.lowercase()
            val pkg = app.packageName.lowercase()
            val belongsToCategory = keywords.any { keyword -> label.contains(keyword) || pkg.contains(keyword) }
            belongsToCategory && (subQuery.isEmpty() || label.startsWith(subQuery) || label.contains(" $subQuery"))
        }

        if (matches.isNotEmpty()) {
            if (matches.size == 1 && subQuery.isNotEmpty()) {
                val matchedApp = matches[0]
                val launchIntent = context.packageManager.getLaunchIntentForPackage(matchedApp.packageName)
                if (launchIntent != null) {
                    context.startActivity(launchIntent)
                    logs.add("Executing shortcut: Opening ${matchedApp.label}...")
                    return
                }
            } else {
                logs.add("--- [${categoryKey.uppercase()}] CATEGORY MATCHES ---")
                matches.forEach { logs.add("-> ${it.label}") }
                return
            }
        }
        // If we have a subQuery but no category matches, fall through to general search
        if (subQuery.isEmpty()) return 
    }

    // 3. Fallback: General App Search (direct typing)
    val generalMatch = appsCache.find { it.label.lowercase() == cleanInput }
        ?: appsCache.find { it.label.lowercase().startsWith(cleanInput) }
        ?: appsCache.find { it.label.lowercase().contains(cleanInput) }

    if (generalMatch != null) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(generalMatch.packageName)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
            logs.add("Direct match found: Opening ${generalMatch.label}...")
            return
        }
    }

    logs.add("Terminal Error: Command '$cleanInput' not mapped.")
}

fun deployLiveHudDashboard(context: Context, logs: SnapshotStateList<String>) {
    val host = getDeviceModelName().uppercase()
    val batteryPct = getBatteryPercentage(context)
    val thermal = getBatteryTemperature(context)
    val network = getNetworkType(context)
    val storageStr = getStorageData()
    val ramStr = getRamData(context)

    val ramPct = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        (((mi.totalMem - mi.availMem).toDouble() / mi.totalMem.toDouble()) * 100).toInt()
    } catch(e: Exception) { 50 }

    val generateBar = { pct: Int ->
        val totalBlocks = 10
        val filledBlocks = (pct / 10).coerceIn(0, totalBlocks)
        val emptyBlocks = totalBlocks - filledBlocks
        "█".repeat(filledBlocks) + "░".repeat(emptyBlocks)
    }
    val hostName = getDeviceModelName()

    val batteryBar = generateBar(batteryPct)
    val ramBar = generateBar(ramPct)

    val hudLayout = """
        
           .-""-.       [ SYSTEM METRICS ENGINE ]
        /  _   _  \     -------------------------
        |  (o) (o) |    HOST: root@$hostName
        |   _\ /_  |    OS: Android ${android.os.Build.VERSION.RELEASE}
        \   '---'  /    KERNEL: ${System.getProperty("os.version")}
          '-...-'       MEMORY: $storageStr
                        UPTIME: ${android.os.SystemClock.elapsedRealtime() / 60000} mins
                        BATTERY: $batteryBar $batteryPct%
                        
        [NODE MATRIX ONLINE] -> TARGET_ID: $host
        ====================================================
        // INSTANT HARDWARE RECONNAISSANCE LAYER
        ====================================================
        [+] CORE PROCESSOR STATUS  : STABLE // OPERATIONAL
        [+] VOLATILE SYSTEM MEMORY : $ramPct% CAPACITY
            GRID: [$ramBar] -> REG: $ramStr
            
        [+] LOCAL STORAGE SECTORS  : ANALYSIS COMPLETE
            GRID: $storageStr
            
        [+] SYSTEM THERMALS (BAT)  : $thermal CORE TEMP
        ====================================================
        // COMMUNICATIONS LINK & NETWORK GRID
        ====================================================
        [+] ACTIVE DEPLOYED UPLINK : $network
        [+] MAINFRAME NODE POWER   : $batteryPct% VOLTAGE
            GRID: [$batteryBar] -> STATUS: CHARGED
    """.trimIndent()

    MainScope().launch {
        hudLayout.split("\n").forEach { line ->
            streamTerminalOutput(line, logs, delayMillis = 5)
        }
    }
}
