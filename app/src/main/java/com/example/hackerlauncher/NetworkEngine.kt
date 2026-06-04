package com.example.hackerlauncher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.concurrent.TimeUnit

private val productionClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS) // Extended timeout for slower mobile routes
    .readTimeout(15, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

suspend fun fetchLiveTechNews(): List<String> = withContext(Dispatchers.IO) {
    val headlines = mutableListOf<String>()

    val request = Request.Builder()
        // Swapping to a highly reliable world news feed to test interface throughput
        .url("https://nytimes.com")
        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
        .build()

    try {
        productionClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                val rawXmlText = response.body?.string()?.trim() ?: ""
                val factory = XmlPullParserFactory.newInstance()
                val xpp = factory.newPullParser()
                xpp.setInput(StringReader(rawXmlText))

                var eventType = xpp.eventType
                var currentTag = ""
                var insideItem = false

                while (eventType != XmlPullParser.END_DOCUMENT && headlines.size < 5) {
                    if (eventType == XmlPullParser.START_TAG) {
                        currentTag = xpp.name
                        if (currentTag.lowercase() == "item") insideItem = true
                    } else if (eventType == XmlPullParser.TEXT) {
                        val textValue = xpp.text.trim()
                        if (insideItem && currentTag.lowercase() == "title" && textValue.isNotEmpty()) {
                            headlines.add("[LIVE INTEL]: $textValue")
                            insideItem = false
                        }
                    }
                    eventType = xpp.next()
                }
            } else {
                headlines.add("NETWORK CRITICAL: Server responded with status code ${response.code}")
            }
        }
    } catch (e: Exception) {
        // This will now stream the raw system-level connection fault straight to your UI
        headlines.add("HARDWARE FAULT CORE: ${e.javaClass.simpleName} -> ${e.localizedMessage}")
    }

    if (headlines.isEmpty()) {
        headlines.add("PIPELINE EMPTY: Connection succeeded but data stream was blank.")
    }
    return@withContext headlines
}
