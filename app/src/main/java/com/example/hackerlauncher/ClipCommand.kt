package com.example.hackerlauncher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.snapshots.SnapshotStateList

// ─────────────────────────────────────────────────────────────
//  CLIP COMMAND HANDLER
//
//  Usage:
//    clip              → read current clipboard contents
//    clip [text]       → write text to clipboard
//    clip clear        → clear the clipboard
//    clip history      → show last 5 copied items (in-session)
// ─────────────────────────────────────────────────────────────

// In-session clipboard history (cleared when app restarts)
private val clipHistory = ArrayDeque<String>(5)

fun runClipCommand(
    arg: String,
    context: Context,
    logs: SnapshotStateList<String>
) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    when {

        // ── clip (no arg) → READ ──────────────────────────────
        arg.isEmpty() -> {
            if (!manager.hasPrimaryClip()) {
                logs.add(">> [CLIP] Clipboard is empty.")
                return
            }
            val item = manager.primaryClip?.getItemAt(0)
            val text = item?.coerceToText(context)?.toString()
            if (text.isNullOrBlank()) {
                logs.add(">> [CLIP] Clipboard is empty or contains non-text data.")
            } else {
                logs.add(">> [CLIP] Clipboard contents:")
                logs.add("   ┌─────────────────────────────────────")
                // Wrap long content at 48 chars per line for terminal readability
                text.chunked(48).forEach { line -> logs.add("   │ $line") }
                logs.add("   └─────────────────────────────────────")
                logs.add("   ${text.length} character(s)")
            }
        }

        // ── clip clear → CLEAR ────────────────────────────────
        arg.trim().lowercase() == "clear" -> {
            // Android 28+ — setPrimaryClip with empty string is the safest approach
            manager.setPrimaryClip(ClipData.newPlainText("cleared", ""))
            logs.add(">> [CLIP] Clipboard cleared.")
        }

        // ── clip history → SHOW HISTORY ───────────────────────
        arg.trim().lowercase() == "history" -> {
            if (clipHistory.isEmpty()) {
                logs.add(">> [CLIP] No history yet this session.")
                logs.add("   History is tracked from the moment you use 'clip [text]'.")
            } else {
                logs.add(">> [CLIP] Session history (newest first):")
                clipHistory.reversed().forEachIndexed { i, entry ->
                    val preview = if (entry.length > 40) entry.take(40) + "…" else entry
                    logs.add("   [${i + 1}] $preview")
                }
            }
        }

        // ── clip [text] → WRITE ───────────────────────────────
        else -> {
            val text = arg.trim()
            val clip = ClipData.newPlainText("HackerLauncher", text)
            manager.setPrimaryClip(clip)

            // Track in session history (max 5 items)
            if (clipHistory.size >= 5) clipHistory.removeFirst()
            clipHistory.addLast(text)

            val preview = if (text.length > 40) text.take(40) + "…" else text
            logs.add(">> [CLIP] Copied to clipboard:")
            logs.add("   \"$preview\"")
            logs.add("   ${text.length} character(s) — ready to paste anywhere")
        }
    }
}