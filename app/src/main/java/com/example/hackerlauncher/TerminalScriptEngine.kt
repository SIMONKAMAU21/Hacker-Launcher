package com.example.hackerlauncher

import androidx.compose.runtime.snapshots.SnapshotStateList
import kotlinx.coroutines.delay

/**
 * Extreme Script Utility: Takes a sentence and streams it into the
 * terminal UI logs letter-by-letter to simulate a live diagnostic scan.
 */
suspend fun streamTerminalOutput(
    fullText: String,
    logs: SnapshotStateList<String>,
    delayMillis: Long = 5
) {
    var currentString = ""
    // Add an empty line placeholder to the UI log array that we can update dynamically
    logs.add("")
    val targetIndex = logs.size - 1

    // Loop through every single character sequentially
    for (char in fullText) {
        currentString += char
        logs[targetIndex] = currentString // Replace the placeholder row with the growing word
        delay(delayMillis)                // Pause execution for a millisecond to create a typewriter speed
    }
}
