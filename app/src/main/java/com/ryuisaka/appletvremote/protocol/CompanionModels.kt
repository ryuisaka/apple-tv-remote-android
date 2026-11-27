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
    val isBuiltInPreset: Boolean = false,
    val candidateBundleIds: List<String> = listOf(bundleId),
    val urlSchemes: List<String> = emptyList()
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
 * Popular Korean & global Apple TV apps with verified App Store IDs, tvOS bundle IDs,
 * and URL scheme fallbacks.
 */
object PresetApps {
    data class PresetMeta(
        val key: String,
        val appStoreTrackIds: List<Long> = emptyList(),
        val bundleIds: List<String>,
        val urlSchemes: List<String> = emptyList(),
        val displayName: String,
        val shortBadge: String,
        val accentColorHex: Long
    )

    val presets = listOf(
        PresetMeta(
            key = "btv",
            appStoreTrackIds = listOf(1551042789L),
            bundleIds = listOf(
                "com.skbroadband.BtvOnA",
                "com.skbroadband.btv",
                "com.skb.btv",
                "kr.co.skbroadband.btv"
            ),
            urlSchemes = listOf("btv://", "btvona://"),
            displayName = "B tv",
            shortBadge = "B tv",
            accentColorHex = 0xFFFF5722
        ),
        PresetMeta(
            key = "youtube",
            bundleIds = listOf("com.google.ios.youtube"),
            urlSchemes = listOf("youtube://"),
            displayName = "YouTube",
            shortBadge = "YT",
            accentColorHex = 0xFFFF1744
        ),
        PresetMeta(
            key = "netflix",
            bundleIds = listOf("com.netflix.Netflix"),
            urlSchemes = listOf("nflx://"),
            displayName = "Netflix",
            shortBadge = "N",
            accentColorHex = 0xFFE50914
        ),
        PresetMeta(
            key = "coupangplay",
            appStoreTrackIds = listOf(1542819029L),
            bundleIds = listOf(
                "com.coupang.play",
                "com.coupang.CoupangPlay",
                "com.coupang.play.tvos",
                "com.coupang.mobile.play"
            ),
            urlSchemes = listOf("coupangplay://"),
            displayName = "쿠팡플레이",
            shortBadge = "쿠팡",
            accentColorHex = 0xFF00A8E8
        ),
        PresetMeta(
            key = "tving",
            appStoreTrackIds = listOf(407372596L),
            bundleIds = listOf(
                "com.tving.iphone001",
                "net.cj.cjhv.gs.tving",
                "com.tving.tving",
                "com.tving.tvos"
            ),
            urlSchemes = listOf("tving://"),
            displayName = "TVING",
            shortBadge = "TVING",
            accentColorHex = 0xFFFF153C
        ),
        PresetMeta(
            key = "wavve",
            appStoreTrackIds = listOf(1482866760L, 326626573L),
            bundleIds = listOf(
                "com.pooq.iphone",
                "kr.co.pooq.aq",
                "kr.co.contentwavve.wavve",
                "kr.co.captv.pooqV2"
            ),
            urlSchemes = listOf("wavve://", "pooq://"),
            displayName = "Wavve",
            shortBadge = "W",
            accentColorHex = 0xFF1E5EFF
        ),
        PresetMeta(
            key = "disneyplus",
            appStoreTrackIds = listOf(1446075923L),
            bundleIds = listOf("com.disney.disneyplus"),
            urlSchemes = listOf("disneyplus://"),
            displayName = "Disney+",
            shortBadge = "D+",
            accentColorHex = 0xFF113CCF
        ),
        PresetMeta(
            key = "watcha",
            appStoreTrackIds = listOf(644185507L),
            bundleIds = listOf(
                "com.frograms.watcha",
                "com.frograms.wplay",
                "com.frograms.watchaplay"
            ),
            urlSchemes = listOf("watcha://"),
            displayName = "왓챠",
            shortBadge = "왓챠",
            accentColorHex = 0xFFFF0558
        ),
        PresetMeta(
            key = "chzzk",
            appStoreTrackIds = listOf(6472622706L),
            bundleIds = listOf(
                "com.navercorp.navergame",
                "com.navercorp.chzzk"
            ),
            urlSchemes = listOf("chzzk://"),
            displayName = "치지직",
            shortBadge = "치지직",
            accentColorHex = 0xFF00FFA3
        ),
        PresetMeta(
            key = "appletv",
            bundleIds = listOf("com.apple.TVWatchList"),
            displayName = "Apple TV",
            shortBadge = "tv+",
            accentColorHex = 0xFF64748B
        ),
        PresetMeta(
            key = "appstore",
            bundleIds = listOf("com.apple.TVAppStore"),
            displayName = "App Store",
            shortBadge = "A",
            accentColorHex = 0xFF0EA5E9
        ),
        PresetMeta(
            key = "settings",
            bundleIds = listOf("com.apple.TVSettings"),
            displayName = "설정",
            shortBadge = "⚙",
            accentColorHex = 0xFF475569
        )
    )

    fun buildPresetAppInfo(
        preset: PresetMeta,
        resolvedStoreBundles: Map<Long, String>
    ): TvAppInfo {
        val dynamicIds = preset.appStoreTrackIds.mapNotNull { resolvedStoreBundles[it] }
        val allCandidates = (dynamicIds + preset.bundleIds).distinct()
        return TvAppInfo(
            bundleId = allCandidates.first(),
            name = preset.displayName,
            isBuiltInPreset = true,
            candidateBundleIds = allCandidates,
            urlSchemes = preset.urlSchemes
        )
    }

    fun accentColorFor(bundleId: String, appName: String): Long {
        val lowerName = appName.lowercase()
        val matched = presets.firstOrNull { preset ->
            preset.bundleIds.any { it.equals(bundleId, ignoreCase = true) } ||
                lowerName.contains(preset.displayName.lowercase()) ||
                (preset.key == "btv" && (lowerName.contains("b tv") || lowerName.contains("btv")))
        }
        if (matched != null) return matched.accentColorHex
        val palette = listOf(
            0xFF3B82F6, 0xFF8B5CF6, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF06B6D4
        )
        return palette[(bundleId.hashCode() and 0x7FFFFFFF) % palette.size]
    }
}
