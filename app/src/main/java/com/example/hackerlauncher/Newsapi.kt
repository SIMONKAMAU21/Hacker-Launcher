package com.example.hackerlauncher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL

// ─────────────────────────────────────────────────────────────
//  DATA MODEL
// ─────────────────────────────────────────────────────────────

data class NewsItem(
    val title: String,
    val source: String,
    val score: Int,
    val url: String,
    val description: String = "",  // Summary/snippet from the article
    val id: Int = 0                // HN story ID for opening
)

// ─────────────────────────────────────────────────────────────
//  TOPIC → SEARCH KEYWORD MAP
// ─────────────────────────────────────────────────────────────

private val TOPIC_MAP = mapOf(
    "ai"       to "artificial intelligence",
    "ml"       to "machine learning",
    "crypto"   to "cryptocurrency",
    "android"  to "android",
    "kotlin"   to "kotlin",
    "linux"    to "linux",
    "kenya"    to "kenya",
    "startup"  to "startup",
    "security" to "cybersecurity",
    "space"    to "space",
    "gaming"   to "gaming",
    "web"      to "web development",
    "python"   to "python",
    "rust"     to "rust programming"
)

// ─────────────────────────────────────────────────────────────
//  HACKER NEWS  (free, no API key)
// ─────────────────────────────────────────────────────────────

suspend fun fetchHackerNews(topic: String? = null, limit: Int = 5): List<NewsItem> =
    withContext(Dispatchers.IO) {
        try {
            val idsJson = URL("https://hacker-news.firebaseio.com/v0/topstories.json").readText()
            val ids = JSONArray(idsJson)

            val items = mutableListOf<NewsItem>()
            var checked = 0
            val checkLimit = if (topic != null) 60 else limit * 2

            while (items.size < limit && checked < minOf(checkLimit, ids.length())) {
                val id = ids.getInt(checked++)
                try {
                    val itemJson = URL("https://hacker-news.firebaseio.com/v0/item/$id.json").readText()
                    val obj = JSONObject(itemJson)
                    val title = obj.optString("title", "")
                    val url   = obj.optString("url", "https://news.ycombinator.com/item?id=$id")
                    val score = obj.optInt("score", 0)
                    val type  = obj.optString("type", "")

                    // Use if-checks instead of continue (avoids Kotlin < 2.2 inline lambda restriction)
                    val topicMatch = if (topic != null) {
                        val keyword = TOPIC_MAP[topic] ?: topic
                        title.contains(keyword, ignoreCase = true) ||
                                url.contains(topic, ignoreCase = true)
                    } else {
                        true
                    }

                    if (title.isNotBlank() && type == "story" && topicMatch) {
                        items.add(NewsItem(
                            title = title,
                            source = "HackerNews",
                            score = score,
                            url = url,
                            description = obj.optString("text", "").take(200), // First 200 chars
                            id = id
                        ))
                    }
                } catch (_: Exception) { }
            }
            items
        } catch (e: Exception) {
            listOf(NewsItem("Network error: ${e.message}", "error", 0, ""))
        }
    }

// ─────────────────────────────────────────────────────────────
//  NEWSAPI.ORG  (free tier: 100 req/day)
//  Get your free key at https://newsapi.org/register
// ─────────────────────────────────────────────────────────────

private const val NEWS_API_KEY = "YOUR_NEWSAPI_KEY_HERE"  // ← paste your key here

suspend fun fetchNewsApi(query: String = "technology", limit: Int = 5): List<NewsItem> =
    withContext(Dispatchers.IO) {
        try {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val url = "https://newsapi.org/v2/everything" +
                    "?q=$encoded&language=en&sortBy=publishedAt&pageSize=$limit" +
                    "&apiKey=$NEWS_API_KEY"
            val json = JSONObject(URL(url).readText())
            val articles = json.getJSONArray("articles")

            (0 until articles.length()).map { i ->
                val a = articles.getJSONObject(i)
                NewsItem(
                    title  = a.optString("title", "No title"),
                    source = a.optJSONObject("source")?.optString("name", "NewsAPI") ?: "NewsAPI",
                    score  = 0,
                    url    = a.optString("url", ""),
                    description = a.optString("description", "").take(300),  // First 300 chars
                    id = i
                )
            }
        } catch (e: Exception) {
            listOf(NewsItem("NewsAPI error: ${e.message}", "error", 0, ""))
        }
    }

// ─────────────────────────────────────────────────────────────
//  MAIN ENTRY — called from processTerminalCommand
//  Auto-falls back to HN if no NewsAPI key set
// ─────────────────────────────────────────────────────────────

suspend fun fetchLiveTechNews(topic: String? = null, limit: Int = 5): List<String> {
    val useNewsApi = NEWS_API_KEY != "YOUR_NEWSAPI_KEY_HERE"

    val items = if (useNewsApi) {
        val query = if (topic != null) TOPIC_MAP[topic] ?: topic else "technology"
        fetchNewsApi(query, limit)
    } else {
        fetchHackerNews(topic, limit)
    }

    // Update the global cache so `read` command can access items
    NewsCache.updateCache(items)

    if (items.isEmpty()) return listOf(">> No stories found for topic: $topic")

    return buildList {
        add(">> SOURCE: ${if (useNewsApi) "NewsAPI.org" else "HackerNews"} ${if (topic != null) "| FILTER: $topic" else ""}")
        add("─".repeat(60))
        items.forEachIndexed { i, item ->
            add("[${i + 1}] ${item.title}")
            if (item.score > 0) add("    ▲ ${item.score} pts  •  ${item.source}")
            else add("    •  ${item.source}")

            // Show description/summary if available
            if (item.description.isNotBlank()) {
                val desc = item.description
                    .replace("\n", " ")  // Remove newlines
                    .take(250)           // Limit to 250 chars
                add("    └─ $desc...")
            }

            add("    📖 read ${i + 1}  to open full article")
            add("")
        }
        add("─".repeat(60))
        add(">> ${items.size} stories loaded. Type 'news [topic]' to filter.")
        add(">> Topics: ai, ml, crypto, android, kotlin, kenya,")
        add("           linux, security, space, gaming, startup, web")
        add(">> Usage: read 1  (opens story #1 in browser)")
    }
}