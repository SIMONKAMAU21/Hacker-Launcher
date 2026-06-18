package com.example.hackerlauncher

import androidx.compose.runtime.snapshots.SnapshotStateList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import java.net.URLConnection

// ─────────────────────────────────────────────────────────────
//  ARTICLE TEXT EXTRACTOR
//
//  Fetches HTML from URL and extracts article text.
//  Uses basic heuristics since we can't add external libraries.
//  Works with most news sites (BBC, CNN, TechCrunch, HN, Medium, etc.)
// ─────────────────────────────────────────────────────────────

suspend fun fetchAndDisplayArticle(
    url: String,
    title: String,
    logs: SnapshotStateList<String>
) = withContext(Dispatchers.IO) {
    try {
        logs.add(">> [READING] Fetching article...")
        logs.add("   URL: $url")
        logs.add("")

        // Fetch HTML with timeout
        val html = fetchHtmlWithTimeout(url, timeoutMs = 10000)

        // Extract article text using heuristics
        val text = extractArticleText(html)

        if (text.isBlank()) {
            withContext(Dispatchers.Main) {
                logs.add(">> [ERROR] Could not extract article text from this URL")
                logs.add("   Some sites block scraping. Try opening in browser:")
                logs.add("   open $url")
            }
            return@withContext
        }

        withContext(Dispatchers.Main) {
            logs.add("╔═══════════════════════════════════════════════════════╗")
            logs.add("║  $title".take(55).padEnd(55) + "║")
            logs.add("╚═══════════════════════════════════════════════════════╝")
            logs.add("")

            // Display text wrapped at 55 chars for terminal readability
            val wrapped = wrapText(text, 55)
            wrapped.forEach { line ->
                streamTerminalOutput(line, logs, delayMillis = 3)
            }

            logs.add("")
            logs.add("─".repeat(55))
            logs.add(">> End of article. Type 'news' to fetch more stories.")
        }
    } catch (e: Exception) {
        withContext(Dispatchers.Main) {
            logs.add(">> [ERROR] Failed to fetch article:")
            logs.add("   ${e.message}")
            logs.add("")
            logs.add("   Try opening in browser with: open $url")
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  FETCH HTML WITH TIMEOUT
// ─────────────────────────────────────────────────────────────

private fun fetchHtmlWithTimeout(url: String, timeoutMs: Int = 10000): String {
    val connection = URL(url).openConnection() as URLConnection
    connection.connectTimeout = timeoutMs
    connection.readTimeout = timeoutMs
    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android)")

    return connection.getInputStream().bufferedReader().use { it.readText() }
}

// ─────────────────────────────────────────────────────────────
//  EXTRACT ARTICLE TEXT FROM HTML
//
//  Heuristic approach:
//  1. Remove scripts, styles, nav, ads
//  2. Look for common article containers (article, main, post, entry)
//  3. Extract paragraphs and clean up
// ─────────────────────────────────────────────────────────────

private fun extractArticleText(html: String): String {
    var text = html

    // Remove script and style tags
    text = text.replace(Regex("<script[^>]*>.*?</script>", RegexOption.DOT_MATCHES_ALL), "")
    text = text.replace(Regex("<style[^>]*>.*?</style>", RegexOption.DOT_MATCHES_ALL), "")
    text = text.replace(Regex("<noscript[^>]*>.*?</noscript>", RegexOption.DOT_MATCHES_ALL), "")

    // Remove common non-content containers
    text = text.replace(Regex("<nav[^>]*>.*?</nav>", RegexOption.DOT_MATCHES_ALL), "")
    text = text.replace(Regex("<footer[^>]*>.*?</footer>", RegexOption.DOT_MATCHES_ALL), "")
    text = text.replace(Regex("<header[^>]*>.*?</header>", RegexOption.DOT_MATCHES_ALL), "")
    text = text.replace(Regex("class=['\"].*?(ad|sidebar|related|comments?)['\"][^>]*>.*?</[^>]+>", RegexOption.DOT_MATCHES_ALL), "")

    // Try to find article container
    val articleMatch = Regex("<(article|main|div[^>]*class=['\"].*?post|entry|content['\"])[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).find(text)
    val content = if (articleMatch != null) articleMatch.groupValues[2] else text

    // Extract paragraphs
    val paragraphs = mutableListOf<String>()
    Regex("<p[^>]*>(.*?)</p>", RegexOption.DOT_MATCHES_ALL).findAll(content).forEach { match ->
        val para = match.groupValues[1]
            .replace(Regex("<[^>]+>"), "")  // Remove all HTML tags
            .replace(Regex("&nbsp;"), " ")
            .replace(Regex("&quot;"), "\"")
            .replace(Regex("&amp;"), "&")
            .replace(Regex("&lt;"), "<")
            .replace(Regex("&gt;"), ">")
            .replace(Regex("\n+"), " ")
            .trim()

        if (para.isNotBlank() && para.length > 20) {
            paragraphs.add(para)
        }
    }

    // If no paragraphs found, try extracting text more aggressively
    if (paragraphs.isEmpty()) {
        text = content
            .replace(Regex("<[^>]+>"), "")
            .replace(Regex("&nbsp;"), " ")
            .replace(Regex("&quot;"), "\"")
            .replace(Regex("&amp;"), "&")
            .replace(Regex("&lt;"), "<")
            .replace(Regex("&gt;"), ">")
        paragraphs.addAll(text.split("\n").map { it.trim() }.filter { it.length > 20 })
    }

    return paragraphs.take(50).joinToString("\n\n")  // Limit to first 50 paragraphs
}

// ─────────────────────────────────────────────────────────────
//  WORD WRAP TEXT FOR TERMINAL
// ─────────────────────────────────────────────────────────────

private fun wrapText(text: String, width: Int = 55): List<String> {
    val lines = mutableListOf<String>()

    text.split("\n").forEach { paragraph ->
        if (paragraph.isBlank()) {
            lines.add("")
        } else {
            var currentLine = ""
            paragraph.split(" ").forEach { word ->
                if ((currentLine.length + word.length + 1) <= width) {
                    currentLine = if (currentLine.isEmpty()) word else "$currentLine $word"
                } else {
                    if (currentLine.isNotEmpty()) lines.add(currentLine)
                    currentLine = word
                }
            }
            if (currentLine.isNotEmpty()) lines.add(currentLine)
        }
    }

    return lines
}