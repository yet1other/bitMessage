package com.yet1other.bit.domain.settings

import kotlinx.coroutines.flow.Flow

/** C10 Appearance: Same as system, Light, Dark. */
enum class ThemeMode { System, Light, Dark }

/** C10 About. */
data class AboutInfo(val version: String, val protocolVersion: Int)

/** The app version as the platform names it (Android versionName, iOS CFBundleShortVersionString). */
data class AppVersion(val name: String)

/** Each choice is one `setting` row (architecture §6.1). M2: the theme. */
interface SettingsRepository {
    val theme: Flow<ThemeMode>

    suspend fun setTheme(mode: ThemeMode)

    val about: AboutInfo
}
