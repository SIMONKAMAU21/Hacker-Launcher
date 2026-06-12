package com.example.hackerlauncher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// ─────────────────────────────────────────────────────────────
//  COMMAND HISTORY MANAGER
//
//  - Persists history across app restarts via SharedPreferences
//  - Max 100 entries (oldest dropped automatically)
//  - Deduplicates consecutive identical commands
//  - Up arrow   → older command
//  - Down arrow → newer command / back to live input
// ─────────────────────────────────────────────────────────────

private const val PREFS_KEY   = "cmd_history"
private const val MAX_HISTORY = 100

class CommandHistory(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("HackerLauncherPrefs", Context.MODE_PRIVATE)

    // Full ordered list — index 0 = oldest, last = newest
    val entries = mutableListOf<String>()

    // Points into entries during navigation; -1 means "at live input"
    private var cursor = -1

    // Saved live input so we can restore it when navigating back down
    private var savedInput = ""

    // Current text to show in the TextField — observed by Compose
    var currentDisplay by mutableStateOf("")
        private set

    // How many items are saved (exposed for `history` command)
    val size: Int get() = entries.size

    init {
        load()
    }

    // ── LOAD / SAVE ──────────────────────────────────────────

    private fun load() {
        val raw = prefs.getString(PREFS_KEY, "") ?: ""
        entries.clear()
        if (raw.isNotBlank()) {
            entries.addAll(raw.split("\n").filter { it.isNotBlank() })
        }
        resetCursor()
    }

    private fun save() {
        prefs.edit()
            .putString(PREFS_KEY, entries.joinToString("\n"))
            .apply()
    }

    // ── ADD A NEW COMMAND ────────────────────────────────────

    fun push(command: String) {
        val cmd = command.trim()
        if (cmd.isBlank()) return
        // Don't duplicate the last entry
        if (entries.isNotEmpty() && entries.last() == cmd) {
            resetCursor()
            return
        }
        if (entries.size >= MAX_HISTORY) entries.removeAt(0)
        entries.add(cmd)
        save()
        resetCursor()
    }

    // ── NAVIGATION ───────────────────────────────────────────

    // Call when the user presses UP — returns text to put in TextField
    fun navigateUp(liveInput: String): String {
        if (entries.isEmpty()) return liveInput

        if (cursor == -1) {
            // First press: save whatever they were typing
            savedInput = liveInput
            cursor = entries.lastIndex
        } else if (cursor > 0) {
            cursor--
        }

        currentDisplay = entries[cursor]
        return currentDisplay
    }

    // Call when the user presses DOWN — returns text to put in TextField
    fun navigateDown(): String {
        if (cursor == -1) return currentDisplay

        if (cursor < entries.lastIndex) {
            cursor++
            currentDisplay = entries[cursor]
        } else {
            // Back past the newest entry → restore live input
            resetCursor()
            currentDisplay = savedInput
        }

        return currentDisplay
    }

    // Reset navigation state (call after command is submitted)
    fun resetCursor() {
        cursor = -1
        savedInput = ""
        currentDisplay = ""
    }

    // ── HISTORY COMMAND OUTPUT ───────────────────────────────

    fun getDisplayLines(limit: Int = 20): List<String> {
        if (entries.isEmpty()) return listOf(">> [HISTORY] No commands recorded yet.")
        val lines = mutableListOf(">> [HISTORY] Last ${minOf(limit, entries.size)} commands:")
        lines.add("   ─────────────────────────────────────")
        entries.takeLast(limit).reversed().forEachIndexed { i, cmd ->
            lines.add("   [${i + 1}] $cmd")
        }
        lines.add("   ─────────────────────────────────────")
        lines.add("   Total saved: ${entries.size}/$MAX_HISTORY")
        return lines
    }

    fun clear() {
        entries.clear()
        prefs.edit().remove(PREFS_KEY).apply()
        resetCursor()
    }
}