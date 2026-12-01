package com.yet1other.bit.data.settings

import com.yet1other.bit.database.setting.SettingDao
import com.yet1other.bit.domain.settings.AboutInfo
import com.yet1other.bit.domain.settings.AppVersion
import com.yet1other.bit.domain.settings.SettingsRepository
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.protocol.SessionManager
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Inject
internal class DefaultSettingsRepository(
    private val settings: SettingDao,
    version: AppVersion,
) : SettingsRepository {

    override val theme: Flow<ThemeMode> = settings.value(THEME).map { value ->
        ThemeMode.entries.firstOrNull { it.name.lowercase() == value } ?: ThemeMode.System
    }

    override suspend fun setTheme(mode: ThemeMode) = settings.put(THEME, mode.name.lowercase())

    override val about = AboutInfo(version = version.name, protocolVersion = SessionManager.PROTOCOL_VERSION)

    private companion object {
        const val THEME = "theme"
    }
}
