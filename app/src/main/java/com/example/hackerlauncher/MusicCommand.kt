package com.example.hackerlauncher

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Build
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.core.content.ContextCompat

// ─────────────────────────────────────────────────────────────
//  MUSIC COMMAND - Show Currently Playing Song
//
//  Usage:
//    music          → show current track + artist + state
//    music status   → show just playback state
//
//  Requires:
//    - android.permission.MEDIA_CONTENT_CONTROL (in manifest)
//    - Notification access (system settings)
// ─────────────────────────────────────────────────────────────

fun runMusicCommand(
    arg: String,
    context: Context,
    logs: SnapshotStateList<String>
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
        logs.add(">> [MUSIC] Error: Requires Android 5.0+ (MediaSession API)")
        return
    }

    try {
        // Check permission
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.MEDIA_CONTENT_CONTROL
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            logs.add(">> [MUSIC] Permission denied. Enable Notification access:")
            logs.add("   Settings → Apps → Special access → Notification access")
            logs.add("   Toggle your launcher app ON")
            return
        }

        val mediaSessionManager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val activeSessions = try {
            mediaSessionManager.getActiveSessions(null)
        } catch (e: Exception) {
            emptyList()
        }

        if (activeSessions.isEmpty()) {
            logs.add(">> [MUSIC] No active media sessions found.")
            logs.add("   Currently playing: NONE")
            logs.add("")
            logs.add("   To enable:")
            logs.add("   1. Play music in Spotify, YouTube Music, etc")
            logs.add("   2. Make sure notification access is enabled:")
            logs.add("      Settings → Apps → Special access → Notification access")
            return
        }

        // Get the first (most recent) active session
        val controller = activeSessions.first()
        val metadata = controller.metadata
        val playbackState = controller.playbackState

        if (metadata == null || playbackState == null) {
            logs.add(">> [MUSIC] Metadata not available.")
            logs.add("   Try playing music and allow notification access.")
            return
        }

        // Extract song info
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Unknown"
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Unknown"
        val album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "Unknown"
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)
        val position = playbackState.position

        // Playback state
        val isPlaying = playbackState.state == android.media.session.PlaybackState.STATE_PLAYING
        val stateIcon = if (isPlaying) "▶" else "⏸"
        val stateText = if (isPlaying) "PLAYING" else "PAUSED"

        // Format time
        val durationStr = formatTime(duration)
        val positionStr = formatTime(position)

        // Progress bar
        val progressBar = if (duration > 0) {
            val percent = ((position.toDouble() / duration.toDouble()) * 12).toInt().coerceIn(0, 12)
            "█".repeat(percent) + "░".repeat(12 - percent)
        } else {
            "░░░░░░░░░░░░"
        }

        when (arg.trim().lowercase()) {
            "status" -> {
                logs.add(">> [MUSIC] $stateIcon $stateText")
            }
            else -> {
                logs.add("╔════════════════════════════════════════════╗")
                logs.add("║           NOW PLAYING                      ║")
                logs.add("╠════════════════════════════════════════════╣")
                logs.add("║  $stateIcon $title".padEnd(43) + "║")
                logs.add("║  $artist".padEnd(43) + "║")
                logs.add("║  🎵 $album".padEnd(43) + "║")
                logs.add("╠════════════════════════════════════════════╣")
                logs.add("║  [$progressBar] $positionStr / $durationStr".padEnd(43) + "║")
                logs.add("╚════════════════════════════════════════════╝")
            }
        }

    } catch (e: SecurityException) {
        logs.add(">> [MUSIC] SecurityException: Notification access required")
        logs.add("")
        logs.add("   How to enable:")
        logs.add("   1. Go to Settings")
        logs.add("   2. Apps → Special access → Notification access")
        logs.add("   3. Find your launcher and toggle it ON")
    } catch (e: Exception) {
        logs.add(">> [MUSIC] Error: ${e.message}")
        logs.add("   Try playing music first.")
    }
}

// ─────────────────────────────────────────────────────────────
//  HELPER - Format milliseconds to MM:SS
// ─────────────────────────────────────────────────────────────

private fun formatTime(millis: Long): String {
    val seconds = (millis / 1000) % 60
    val minutes = (millis / (1000 * 60)) % 60
    return String.format("%02d:%02d", minutes, seconds)
}