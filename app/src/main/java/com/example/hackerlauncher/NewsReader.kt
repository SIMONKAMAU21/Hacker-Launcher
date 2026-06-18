package com.example.hackerlauncher

import android.content.Context
import androidx.compose.runtime.snapshots.SnapshotStateList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
//  GLOBAL NEWS CACHE
//  Stores the most recent news fetch so `read [n]` can display them
// ─────────────────────────────────────────────────────────────

object NewsCache {
    private var cachedItems = listOf<NewsItem>()

    fun updateCache(items: List<NewsItem>) {
        cachedItems = items
    }

    fun getItem(index: Int): NewsItem? {
        return if (index in 0 until cachedItems.size) cachedItems[index] else null
    }

    fun size(): Int = cachedItems.size
}

// ─────────────────────────────────────────────────────────────
//  READ COMMAND - Displays full article text in terminal
//
//  Usage:
//    read 1        → fetch and display story #1 in terminal
//    read 3        → fetch and display story #3 in terminal
//
//  Note: Must run `news` command first to populate the cache
// ─────────────────────────────────────────────────────────────

fun runReadCommand(
    arg: String,
    context: Context,
    logs: SnapshotStateList<String>,
    scope: CoroutineScope
) {
    if (arg.isEmpty()) {
        logs.add(">> [READ] Usage: read [number]")
        logs.add("   First run 'news' to fetch stories, then:")
        logs.add("   read 1  → display story #1 in terminal")
        logs.add("   read 2  → display story #2 in terminal")
        return
    }

    val index = arg.trim().toIntOrNull()
    if (index == null) {
        logs.add(">> [READ] Error: '$arg' is not a number")
        return
    }

    val item = NewsCache.getItem(index - 1)  // 1-indexed from user
    if (item == null) {
        logs.add(">> [READ] Story #$index not found.")
        logs.add("   Available: 1-${NewsCache.size()}")
        return
    }

    // Fetch and display in coroutine to avoid blocking UI
    scope.launch {
        fetchAndDisplayArticle(item.url, item.title, logs)
    }
}