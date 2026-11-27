package com.ryuisaka.appletvremote.protocol

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resolves exact iOS/tvOS App Store bundleIdentifiers from official Apple App Store track IDs.
 * Used as an automatic fallback when Apple TV does not return FetchLaunchableApplicationsEvent.
 */
object ItunesBundleResolver {

    suspend fun lookupBundleIds(trackIds: List<Long>): Map<Long, String> = withContext(Dispatchers.IO) {
        if (trackIds.isEmpty()) return@withContext emptyMap()
        val result = LinkedHashMap<Long, String>()
        runCatching {
            val idsParam = trackIds.distinct().joinToString(",")
            val url = URL("https://itunes.apple.com/lookup?id=$idsParam&country=kr")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(body)
                    val arr = json.optJSONArray("results") ?: return@runCatching
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val trackId = item.optLong("trackId", 0L)
                        val bundleId = item.optString("bundleId", "")
                        if (trackId > 0L && bundleId.isNotBlank()) {
                            result[trackId] = bundleId
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
        result
    }
}
