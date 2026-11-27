package com.ryuisaka.appletvremote.storage

import android.content.Context
import android.util.Base64
import com.ryuisaka.appletvremote.protocol.DiscoveredAppleTv
import com.ryuisaka.appletvremote.protocol.PairingCredentials
import com.ryuisaka.appletvremote.protocol.TouchpadMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists Apple TV pairing credentials, last connected device, touchpad mode,
 * and pinned app shortcuts locally on the phone (no external servers or accounts).
 */
class CredentialStore(context: Context) {
    private val prefs = context.getSharedPreferences("apple_tv_remote_prefs", Context.MODE_PRIVATE)

    fun saveCredentials(deviceId: String, creds: PairingCredentials) {
        val json = JSONObject().apply {
            put("clientId", creds.clientId)
            put("clientLtsk", Base64.encodeToString(creds.clientLtsk, Base64.NO_WRAP))
            put("clientLtpk", Base64.encodeToString(creds.clientLtpk, Base64.NO_WRAP))
            put("accessoryId", creds.accessoryId)
            put("accessoryLtpk", Base64.encodeToString(creds.accessoryLtpk, Base64.NO_WRAP))
        }
        prefs.edit().putString("creds_$deviceId", json.toString()).apply()
    }

    fun loadCredentials(deviceId: String): PairingCredentials? {
        val raw = prefs.getString("creds_$deviceId", null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            PairingCredentials(
                clientId = json.getString("clientId"),
                clientLtsk = Base64.decode(json.getString("clientLtsk"), Base64.NO_WRAP),
                clientLtpk = Base64.decode(json.getString("clientLtpk"), Base64.NO_WRAP),
                accessoryId = json.getString("accessoryId"),
                accessoryLtpk = Base64.decode(json.getString("accessoryLtpk"), Base64.NO_WRAP)
            )
        }.getOrNull()
    }

    fun clearCredentials(deviceId: String) {
        prefs.edit().remove("creds_$deviceId").apply()
    }

    fun saveLastDevice(device: DiscoveredAppleTv) {
        val json = JSONObject().apply {
            put("id", device.id)
            put("name", device.name)
            put("host", device.host)
            put("port", device.port)
            put("model", device.model ?: "")
        }
        prefs.edit().putString("last_device", json.toString()).apply()
    }

    fun loadLastDevice(): DiscoveredAppleTv? {
        val raw = prefs.getString("last_device", null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            DiscoveredAppleTv(
                id = json.getString("id"),
                name = json.getString("name"),
                host = json.getString("host"),
                port = json.getInt("port"),
                model = json.optString("model").ifBlank { null }
            )
        }.getOrNull()
    }

    fun saveTouchpadMode(mode: TouchpadMode) {
        prefs.edit().putString("touchpad_mode", mode.name).apply()
    }

    fun loadTouchpadMode(): TouchpadMode {
        val raw = prefs.getString("touchpad_mode", TouchpadMode.SWIPE_STEP.name)
        return runCatching { TouchpadMode.valueOf(raw!!) }.getOrDefault(TouchpadMode.SWIPE_STEP)
    }

    fun savePinnedBundleIds(bundleIds: List<String>) {
        val arr = JSONArray()
        bundleIds.forEach { arr.put(it) }
        prefs.edit().putString("pinned_apps", arr.toString()).apply()
    }

    fun loadPinnedBundleIds(): List<String>? {
        val raw = prefs.getString("pinned_apps", null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.getString(idx) }
        }.getOrNull()
    }

    fun saveResolvedStoreBundles(map: Map<Long, String>) {
        val json = JSONObject()
        for ((trackId, bundleId) in map) {
            json.put(trackId.toString(), bundleId)
        }
        prefs.edit().putString("resolved_store_bundles", json.toString()).apply()
    }

    fun loadResolvedStoreBundles(): Map<Long, String> {
        val raw = prefs.getString("resolved_store_bundles", null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            val out = LinkedHashMap<Long, String>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull() ?: continue
                val bundle = json.optString(k, "")
                if (bundle.isNotBlank()) out[id] = bundle
            }
            out
        }.getOrDefault(emptyMap())
    }
}
