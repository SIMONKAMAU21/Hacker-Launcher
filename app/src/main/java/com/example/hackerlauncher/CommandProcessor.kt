package com.example.hackerlauncher

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ─────────────────────────────────────────────────────────────
//  FONT REGISTRY
//  Since this is a native launcher (not Termux), font changes
//  apply to the terminal text itself via the onFontChanged callback.
//  Add as many entries as you like — just drop .ttf files into
//  assets/fonts/ and register them here.
// ─────────────────────────────────────────────────────────────

val FONT_ALIASES = mapOf(
    "mono"       to "default",
    "default"    to "default",
    "share"      to "share_tech_mono",    // assets/fonts/share_tech_mono.ttf
    "vt323"      to "vt323",              // assets/fonts/vt323.ttf
    "fira"       to "fira_code",          // assets/fonts/fira_code.ttf
    "jetbrains"  to "jetbrains_mono",     // assets/fonts/jetbrains_mono.ttf
    "terminus"   to "terminus",           // assets/fonts/terminus.ttf
    "dos"        to "dos_font"            // assets/fonts/dos_font.ttf
)

// ─────────────────────────────────────────────────────────────
//  MAIN COMMAND PROCESSOR
// ─────────────────────────────────────────────────────────────

fun processTerminalCommand(
    input: String,
    appsCache: List<AppInfo>,
    context: Context,
    logs: SnapshotStateList<String>,
    scope: CoroutineScope,
    onColorChanged: (Color) -> Unit,
    onFontChanged: ((String) -> Unit)? = null   // new callback for font switching
) {
    val cleanInput = input.trim().lowercase()
    if (cleanInput.isEmpty()) return

    val parts = cleanInput.split(" ", limit = 2)
    val command = parts[0]
    val arg = if (parts.size > 1) parts[1].trim() else ""
    // ── SYSTEM COMMANDS ──────────────────────────────────────
    val systemCommands = listOf(
        "h", "cls", "news", "sys", "sysr", "th", "ls",
        "wifi", "bt", "font", "vol", "calc", "open", "ai", "clear","t","cl","!!","history","read","music"
    )

    if (command in systemCommands) {
        when (command) {

            // ── HELP ─────────────────────────────────────────
            "h" -> {
                logs.add("┌─ COMMANDS ──────────────────────────────────┐")
                logs.add("│  h              show this help                │")
                logs.add("│  ls             list all installed apps       │")
                logs.add("│  cls / clear    clear terminal                │")
                logs.add("│  sys            system overview + ASCII art   │")
                logs.add("│  history        show command history          │")
                logs.add("│  read           reads the articles of the news│")
                logs.add("│  !!             Repeats the previous command  │")
                logs.add("├─ NETWORK ───────────────────────────────────┤")
                logs.add("│  wifi           scan nearby networks          │")
                logs.add("│  bt             scan bluetooth devices        │")
                logs.add("├─ NEWS ──────────────────────────────────────┤")
                logs.add("│  news           top tech stories (HackerNews) │")
                logs.add("│  news [topic]   filter: ai ml crypto android  │")
                logs.add("│                 Kenya Linux security space    │")
                logs.add("├─ SYSTEM CONTROL ────────────────────────────┤")
                logs.add("│  vol [0-15]     set media volume              │")
                logs.add("│  vol mute       mute all                      │")
                logs.add("│  font           list available fonts          │")
                logs.add("│  font [name]    switch terminal font          │")
                logs.add("│  th [r/gr/bl/d] change terminal colour        │")
                logs.add("│  cl [text]      copy to clipboard terminal    │")
                logs.add("├─ UTILS ─────────────────────────────────────┤")
                logs.add("│  calc [expr]    calculator  e.g. calc 12*8+4  │")
                logs.add("│  open [url]     open URL in browser           │")
                logs.add("│  ai [question]  ask AI (opens browser)        │")
                logs.add("├─ APP SHORTCUTS ─────────────────────────────┤")
                logs.add("│  c[name]  comms apps  s[name]  browsers       │")
                logs.add("│  m[name]  media apps  t[name]  terminals      │")
                logs.add("└─────────────────────────────────────────────┘")
            }

            // ── CLEAR ────────────────────────────────────────
            "cls", "clear" -> logs.clear()

            // ── NEWS ─────────────────────────────────────────
            "news" -> {
                val topic = if (arg.isNotEmpty()) arg else null
                val label = if (topic != null) "[$topic]" else "[tech]"
                logs.add(">> Fetching news $label ...")
                scope.launch(Dispatchers.IO) {
                    val feed = fetchLiveTechNews(topic = topic, limit = 6)
                    withContext(Dispatchers.Main) {
                        feed.forEach { line ->
                            streamTerminalOutput(line, logs, delayMillis = 12)
                        }
                    }
                }
            }
            "read" -> {
                runReadCommand(arg, context, logs, scope)
            }
            "music" ->{
                runMusicCommand(arg,context,logs)
            }
            // torch
            "t" -> runTorchCommand(arg,context,logs)
            //clip
            "cl"-> runClipCommand(arg,context,logs)
            // ── VOLUME ───────────────────────────────────────
            "vol" -> {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                when {
                    arg == "mute" -> {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                        audio.setStreamVolume(AudioManager.STREAM_RING, 0, 0)
                        logs.add(">> Volume: ALL MUTED")
                    }
                    arg == "max" -> {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0)
                        logs.add(">> Volume: MAX ($maxVol/$maxVol)")
                    }
                    arg.toIntOrNull() != null -> {
                        val level = arg.toInt().coerceIn(0, maxVol)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
                        logs.add(">> Volume: $level/$maxVol  ${"█".repeat(level)}${"░".repeat(maxVol - level)}")
                    }
                    arg.isEmpty() -> {
                        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                        logs.add(">> Volume: $cur/$maxVol  ${"█".repeat(cur)}${"░".repeat(maxVol - cur)}")
                        logs.add("   usage: vol [0-$maxVol] | vol mute | vol max")
                    }
                    else -> logs.add(">> Error: vol [0-$maxVol] | vol mute | vol max")
                }
            }

            // ── FONT ─────────────────────────────────────────
            "font" -> {
                if (arg.isEmpty() || arg == "list") {
                    logs.add(">> Available fonts:")
                    FONT_ALIASES.keys.forEach { name ->
                        val marker = if (name == "mono" || name == "default") " (default)" else ""
                        logs.add("   font $name$marker")
                    }
                    logs.add("   usage: font [name]")
                } else {
                    val resolved = FONT_ALIASES[arg]
                    if (resolved != null) {
                        onFontChanged?.invoke(resolved)
                        logs.add(">> Font changed to: $arg")
                        logs.add("   (drop $resolved.ttf into assets/fonts/ if missing)")
                    } else {
                        logs.add(">> Unknown font: $arg")
                        logs.add("   type 'font list' to see options")
                    }
                }
            }

            // ── CALCULATOR ───────────────────────────────────
            "calc" -> {
                if (arg.isEmpty()) {
                    logs.add(">> usage: calc [expression]")
                    logs.add("   e.g.   calc 12*8+4")
                    logs.add("          calc 100/3")
                    logs.add("          calc 2^10")
                } else {
                    try {
                        val result = evalMathExpression(arg)
                        logs.add(">> $arg = $result")
                    } catch (e: Exception) {
                        logs.add(">> calc error: ${e.message}")
                    }
                }
            }

            // ── OPEN URL ─────────────────────────────────────
            "open" -> {
                if (arg.isEmpty()) {
                    logs.add(">> usage: open [url]  e.g. open github.com")
                } else {
                    val url = if (arg.startsWith("http")) arg else "https://$arg"
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        logs.add(">> Opening: $url")
                    } catch (e: Exception) {
                        logs.add(">> Failed to open URL: ${e.message}")
                    }
                }
            }

            // ── AI (opens browser with query) ─────────────────
            "ai" -> {
                if (arg.isEmpty()) {
                    logs.add(">> usage: ai [question]")
                    logs.add("   e.g.   ai explain recursion in kotlin")
                } else {
                    val query = java.net.URLEncoder.encode(arg, "UTF-8")
                    val url = "https://www.perplexity.ai/search?q=$query"
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        logs.add(">> AI query: $arg")
                        logs.add("   Opening Perplexity...")
                    } catch (e: Exception) {
                        logs.add(">> Error: ${e.message}")
                    }
                }
            }

            // ── THEME ────────────────────────────────────────
            "th" -> {
                if (arg.isEmpty()) {
                    logs.add(">> usage: th [r/gr/bl/d/w/y/p]")
                } else {
                    when (arg) {
                        "r"  -> { onColorChanged(Color(0xFFFF4444)); logs.add(">> Theme: RED ALERT") }
                        "gr" -> { onColorChanged(Color(0xFF00FF41)); logs.add(">> Theme: MATRIX GREEN") }
                        "bl" -> { onColorChanged(Color(0xFF4FC3F7)); logs.add(">> Theme: CYBER BLUE") }
                        "d"  -> { onColorChanged(Color(0xFF69FF47)); logs.add(">> Theme: HACKER GREEN") }
                        "w"  -> { onColorChanged(Color(0xFFE0E0E0)); logs.add(">> Theme: GHOST WHITE") }
                        "y"  -> { onColorChanged(Color(0xFFFFD600)); logs.add(">> Theme: AMBER TERMINAL") }
                        "p"  -> { onColorChanged(Color(0xFFCE93D8)); logs.add(">> Theme: PURPLE HAZE") }
                        "o"  -> { onColorChanged(Color(0xFFFF6D00)); logs.add(">> Theme: LAVA ORANGE") }
                        else -> logs.add(">> Unknown theme: $arg  (r gr bl d w y p o)")
                    }
                }
            }

            // ── LS ───────────────────────────────────────────
            "ls" -> {
                logs.add(">> ${appsCache.size} apps installed:")
                appsCache.sortedBy { it.label }.forEach { logs.add("   ${it.label}") }
            }

            // ── SYS ──────────────────────────────────────────
            "sys" -> {
                logs.add("               .-\"\"\"-.       [ SYSTEM METRICS ENGINE ]")
                logs.add("              /  _   _  \\     ─────────────────────────")
                logs.add("             |  (o) (o)  |    HOST:   root@${getDeviceModelName()}")
                logs.add("             |   _\\ /_   |   OS:     Android ${android.os.Build.VERSION.RELEASE}")
                logs.add("              \\  '---'  /    KERNEL: ${System.getProperty("os.version")}")
                logs.add("               '-...-'        STORAGE: ${getStorageData()}")
                logs.add("                              UPTIME: ${android.os.SystemClock.elapsedRealtime() / 60000} mins")
                logs.add("                              BATTERY: ${getBatteryPercentage(context)}%")
            }

            // ── SYSR (full HUD) ───────────────────────────────
//            "sysr" -> deployLiveHudDashboard(context, logs)

            // ── WIFI / BT ────────────────────────────────────
            "wifi" -> runWifiRadar(context, logs, scope)
            "bt"   -> runBluetoothRadar(context, logs, scope)
        }
        return
    }

    // ── CATEGORY SHORTCUTS  (c, s, m, t) ─────────────────────
    val categories = mapOf(
        "c" to listOf("whatsapp", "messenger", "telegram", "slack", "discord", "signal", "gmail", "mail", "wechat", "viber", "teams", "zoom", "skype"),
        "s" to listOf("chrome", "firefox", "browser", "safari", "opera", "edge"),
        "m" to listOf("spotify", "music", "youtube", "vlc", "netflix", "prime", "hulu", "disney"),
        "t" to listOf("termux", "terminal", "shell", "cmd")
    )

    val categoryKey = cleanInput[0].toString()
    if (categories.containsKey(categoryKey)) {
        val keywords = categories[categoryKey]!!
        val subQuery = if (cleanInput.length > 1) cleanInput.substring(1) else ""

        val matches = appsCache.filter { app ->
            val label = app.label.lowercase()
            val pkg = app.packageName.lowercase()
            val inCategory = keywords.any { label.contains(it) || pkg.contains(it) }
            inCategory && (subQuery.isEmpty() || label.startsWith(subQuery) || label.contains(" $subQuery"))
        }

        if (matches.isNotEmpty()) {
            if (matches.size == 1 && subQuery.isNotEmpty()) {
                val intent = context.packageManager.getLaunchIntentForPackage(matches[0].packageName)
                if (intent != null) {
                    context.startActivity(intent)
                    logs.add(">> Opening ${matches[0].label}...")
                    return
                }
            } else {
                logs.add("── [${categoryKey.uppercase()}] ──────────────────────────")
                matches.forEach { logs.add("   ${it.label}") }
                return
            }
        }
        if (subQuery.isEmpty()) return
    }

    // ── GENERAL APP SEARCH ────────────────────────────────────
    val match = appsCache.find { it.label.lowercase() == cleanInput }
        ?: appsCache.find { it.label.lowercase().startsWith(cleanInput) }
        ?: appsCache.find { it.label.lowercase().contains(cleanInput) }

    if (match != null) {
        val intent = context.packageManager.getLaunchIntentForPackage(match.packageName)
        if (intent != null) {
            context.startActivity(intent)
            logs.add(">> Opening ${match.label}...")
            return
        }
    }

    logs.add(">> Command not found: '$cleanInput'  (type 'h' for help)")
}

// ─────────────────────────────────────────────────────────────
//  SIMPLE MATH EXPRESSION EVALUATOR
//  Handles: + - * / ^ % ( )   No external library needed.
//  Uses a class to carry mutable position state cleanly —
//  avoids the intArrayOf workaround entirely.
// ─────────────────────────────────────────────────────────────

fun evalMathExpression(expr: String): String {
    val result = MathParser(expr.replace(" ", "")).parse()
    return if (result == result.toLong().toDouble()) result.toLong().toString()
    else "%.6f".format(result).trimEnd('0').trimEnd('.')
}

private class MathParser(private val s: String) {
    private var pos = 0

    fun parse(): Double = parseExpr().also {
        if (pos < s.length) throw IllegalArgumentException("Unexpected character: '${s[pos]}'")
    }

    // expr = term (('+' | '-') term)*
    private fun parseExpr(): Double {
        var result = parseTerm()
        while (pos < s.length) {
            when (s[pos]) {
                '+' -> { pos++; result += parseTerm() }
                '-' -> { pos++; result -= parseTerm() }
                else -> break
            }
        }
        return result
    }

    // term = unary (('*' | '/' | '%' | '^') unary)*
    private fun parseTerm(): Double {
        var result = parseUnary()
        while (pos < s.length) {
            when (s[pos]) {
                '*' -> { pos++; result *= parseUnary() }
                '/' -> { pos++; result /= parseUnary() }
                '%' -> { pos++; result %= parseUnary() }
                '^' -> { pos++; result = Math.pow(result, parseUnary()) }
                else -> break
            }
        }
        return result
    }

    // unary = '-'? primary
    private fun parseUnary(): Double {
        if (pos < s.length && s[pos] == '-') { pos++; return -parsePrimary() }
        return parsePrimary()
    }

    // primary = number | '(' expr ')'
    private fun parsePrimary(): Double {
        if (pos < s.length && s[pos] == '(') {
            pos++ // consume '('
            val result = parseExpr()
            if (pos < s.length && s[pos] == ')') pos++ // consume ')'
            else throw IllegalArgumentException("Missing closing parenthesis")
            return result
        }
        val start = pos
        while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
        if (start == pos) throw IllegalArgumentException("Expected number at position $pos")
        return s.substring(start, pos).toDouble()
    }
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
val command = "h"
    val generateBar = { pct: Int ->
        val totalBlocks = 10
        val filledBlocks = (pct / 10).coerceIn(0, totalBlocks)
        val emptyBlocks = totalBlocks - filledBlocks
        "█".repeat(filledBlocks) + "░".repeat(emptyBlocks)

    }
    val btpct = generateBar(batteryPct)
//    val ram = generateBar(ramStr)


    logs.add("welcome to see the commands run $command")
    logs.add("BATTERY $btpct ----- $batteryPct %" )
    logs.add("RAM ---------------- $storageStr")
    logs.add("Thermal ------------ $thermal")






}