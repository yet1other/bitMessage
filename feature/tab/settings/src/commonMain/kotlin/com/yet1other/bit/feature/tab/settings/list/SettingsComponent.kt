package com.yet1other.bit.feature.tab.settings

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.settings.ThemeMode

/**
 * C10 Settings, M2 minimal form: the identity card (colour, nickname, fingerprint, My QR code, Edit), the
 * "only on this phone" note, Appearance and About. Privacy, Network, Chats and media and Emergency wipe come
 * with their milestones.
 */
interface SettingsComponent {
    val model: Value<Model>

    fun onFingerprintToggled()

    fun onMyQrCodeClicked()

    fun onEditClicked()

    fun onNicknameChanged(text: String)

    fun onNicknameSaved()

    fun onAppearanceClicked()

    fun onThemeSelected(mode: ThemeMode)

    fun onAboutClicked()

    fun onDismiss()

    fun onBackClicked()

    enum class Page { Main, About }

    sealed interface Dialog {
        data object MyQrCode : Dialog
        data class EditNickname(val text: String, val error: Boolean) : Dialog
        data object Theme : Dialog
    }

    data class Model(
        val page: Page,
        val nickname: String,
        val initial: String,
        val colorIndex: Int?,
        /** 8 groups of 4 hex digits; the first 2 groups while [fingerprintOpen] is false. */
        val fingerprint: String,
        val fingerprintOpen: Boolean,
        val qrText: String,
        val theme: ThemeMode,
        val version: String,
        val protocolVersion: Int,
        val dialog: Dialog?,
    )

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onBack: () -> Unit): SettingsComponent
    }
}
