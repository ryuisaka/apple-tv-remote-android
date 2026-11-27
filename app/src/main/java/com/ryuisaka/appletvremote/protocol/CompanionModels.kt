package com.ryuisaka.appletvremote.protocol

data class DiscoveredAppleTv(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val model: String? = null
)

data class PairingCredentials(
    val clientId: String,
    val clientLtsk: ByteArray,
    val clientLtpk: ByteArray,
    val accessoryId: String,
    val accessoryLtpk: ByteArray
)

data class TvAppInfo(
    val bundleId: String,
    val name: String,
    val isBuiltInPreset: Boolean = false
)

enum class TouchpadMode {
    SWIPE_STEP,      // Crisp swipe-to-step touchpad (works reliably across B tv, YouTube, Netflix)
    FLUID_TRACKPAD,  // Continuous Siri Remote analog _hidT stream
    DPAD             // Classic directional D-pad buttons
}

enum class HidCommand(val code: Int) {
    Up(1),
    Down(2),
    Left(3),
    Right(4),
    Menu(5),
    Select(6),
    Home(7),
    VolumeUp(8),
    VolumeDown(9),
    Siri(10),
    Screensaver(11),
    Sleep(12),
    Wake(13),
    PlayPause(14),
    ChannelIncrement(15),
    ChannelDecrement(16),
    Guide(17),
    PageUp(18),
    PageDown(19)
}

enum class MediaCommand(val code: Int) {
    Play(1),
    Pause(2),
    NextTrack(3),
    PreviousTrack(4),
    GetVolume(5),
    SetVolume(6),
    SkipBy(7)
}

object CompanionFrameType {
    const val PS_START = 0x03
    const val PS_NEXT = 0x04
    const val PV_START = 0x05
    const val PV_NEXT = 0x06
    const val U_OPACK = 0x07
    const val E_OPACK = 0x08
}

/**
 * Popular Korean & global Apple TV apps (used to enrich icons/badges and provide quick presets
 * even before or alongside live app discovery).
 */
object PresetApps {
    data class PresetMeta(
        val bundleIds: List<String>,
        val displayName: String,
        val shortBadge: String,
        val accentColorHex: Long
    )

    val presets = listOf(
        PresetMeta(
            bundleIds = listOf("com.skbroadband.btvappletv", "com.skb.btv", "com.skbroadband.btv"),
            displayName = "B tv",
            shortBadge = "B tv",
            accentColorHex = 0xFFFF5722
        ),
        PresetMeta(
            bundleIds = listOf("com.google.ios.youtube"),
            displayName = "YouTube",
            shortBadge = "YT",
            accentColorHex = 0xFFFF1744
        ),
        PresetMeta(
            bundleIds = listOf("com.netflix.Netflix"),
            displayName = "Netflix",
            shortBadge = "N",
            accentColorHex = 0xFFE50914
        ),
        PresetMeta(
            bundleIds = listOf("com.coupang.mobile.play", "com.coupang.play.tvos"),
            displayName = "쿠팡플레이",
            shortBadge = "쿠팡",
            accentColorHex = 0xFF00A8E8
        ),
        PresetMeta(
            bundleIds = listOf("net.cj.cjhv.gs.tving", "com.tving.tving"),
            displayName = "TVING",
            shortBadge = "TVING",
            accentColorHex = 0xFFFF153C
        ),
        PresetMeta(
            bundleIds = listOf("kr.co.captv.pooqV2", "com.wavve.player"),
            displayName = "Wavve",
            shortBadge = "W",
            accentColorHex = 0xFF1E5EFF
        ),
        PresetMeta(
            bundleIds = listOf("com.disney.disneyplus"),
            displayName = "Disney+",
            shortBadge = "D+",
            accentColorHex = 0xFF113CCF
        ),
        PresetMeta(
            bundleIds = listOf("com.apple.TVWatchList"),
            displayName = "Apple TV",
            shortBadge = "tv+",
            accentColorHex = 0xFF64748B
        ),
        PresetMeta(
            bundleIds = listOf("com.apple.TVSettings"),
            displayName = "설정",
            shortBadge = "⚙",
            accentColorHex = 0xFF475569
        )
    )

    fun accentColorFor(bundleId: String, appName: String): Long {
        val lowerName = appName.lowercase()
        val matched = presets.firstOrNull { preset ->
            preset.bundleIds.any { it.equals(bundleId, ignoreCase = true) } ||
                lowerName.contains(preset.displayName.lowercase()) ||
                (preset.displayName == "B tv" && (lowerName.contains("b tv") || lowerName.contains("btv")))
        }
        if (matched != null) return matched.accentColorHex
        val palette = listOf(
            0xFF3B82F6, 0xFF8B5CF6, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF06B6D4
        )
        return palette[(bundleId.hashCode() and 0x7FFFFFFF) % palette.size]
    }
}
