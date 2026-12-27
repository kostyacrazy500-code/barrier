package com.barrier.app.data

/** The apps the product is built around. Alternatives cover regional builds. */
data class Preset(
    val pkg: String,
    val name: String,
    val color: Long,
    val letter: String,
    val alternatives: List<String> = emptyList()
)

object Presets {
    const val YOUTUBE = "com.google.android.youtube"
    const val VK = "com.vkontakte.android"

    val ALL = listOf(
        Preset(
            pkg = VK,
            name = "ВКонтакте",
            color = 0xFF4C75A3,
            letter = "VK",
            alternatives = listOf("com.vk.android", "com.vkontakte.android.beta")
        ),
        Preset(
            pkg = "ru.oneme.app",
            name = "MAX",
            color = 0xFF8B5CF6,
            letter = "M"
        ),
        Preset(
            pkg = "org.telegram.messenger",
            name = "Telegram",
            color = 0xFF2AABEE,
            letter = "TG",
            alternatives = listOf(
                "org.telegram.messenger.web",
                "org.telegram.plus",
                "org.thunderdog.challegram"
            )
        ),
        Preset(
            pkg = "com.zhiliaoapp.musically",
            name = "TikTok",
            color = 0xFFFE2C55,
            letter = "TT",
            alternatives = listOf(
                "com.ss.android.ugc.trill",
                "com.ss.android.ugc.aweme"
            )
        ),
        Preset(
            pkg = "com.instagram.android",
            name = "Instagram",
            color = 0xFFE1306C,
            letter = "IG",
            alternatives = listOf(
                "com.instagram.lite",
                "com.instagram.android.beta"
            )
        )
    )

    fun resolvePackage(preset: Preset, installed: Set<String>): String? {
        if (preset.pkg in installed) return preset.pkg
        return preset.alternatives.firstOrNull { it in installed }
    }
}
