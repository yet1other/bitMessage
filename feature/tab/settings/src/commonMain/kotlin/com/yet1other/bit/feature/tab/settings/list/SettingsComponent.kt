package com.yet1other.bit.feature.tab.settings.list

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.dialog.EditNicknameComponent
import kotlinx.serialization.Serializable

/**
 * C10 Settings list, M2 minimal form: the identity card (colour, nickname, fingerprint, My QR code, Edit), the
 * "only on this phone" note, Appearance and About. Privacy, Network, Chats and media and Emergency wipe come
 * with their milestones.
 *
 * Dialogs live in [dialogSlot]. A subpage ([Page]) leaves through [Output.OpenPage]; the parent shows it over
 * the list on a phone and beside it on a wide window.
 */
interface SettingsComponent {
    val model: Value<Model>

    val dialogSlot: Value<ChildSlot<*, Dialog>>

    fun onFingerprintToggled()

    fun onMyQrCodeClicked()

    fun onEditClicked()

    /** Appearance has one setting, so it opens the Theme dialog, not a subpage. */
    fun onAppearanceClicked()

    fun onThemeSelected(mode: ThemeMode)

    fun onAboutClicked()

    fun onDialogDismissed()

    /** The settings subpages. */
    @Serializable
    enum class Page { About }

    data class Model(
        val nickname: String,
        val initial: String,
        val colorIndex: Int?,
        /** 8 groups of 4 hex digits; the first 2 groups while [fingerprintOpen] is false. */
        val fingerprint: String,
        val fingerprintOpen: Boolean,
        val qrText: String,
        val theme: ThemeMode,
        val version: String,
    )

    sealed interface Dialog {
        data object MyQrCode : Dialog
        class EditNickname(val component: EditNicknameComponent) : Dialog
        data object Theme : Dialog
    }

    sealed interface Output {
        data class OpenPage(val page: Page) : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): SettingsComponent
    }
}
