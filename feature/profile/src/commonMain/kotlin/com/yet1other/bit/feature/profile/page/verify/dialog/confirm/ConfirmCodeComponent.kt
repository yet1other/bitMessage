package com.yet1other.bit.feature.profile.page.verify.dialog.confirm

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent

/**
 * The phone whose code was scanned (Profile.dc.html "scanned-confirm"): "Sam scanned your code.", the peer with the
 * start of the fingerprint, "Check that Sam's screen shows the same code:" and the check code, then "Codes are
 * different" and "Codes match" (ADR-013, M5). No Default.
 */
interface ConfirmCodeComponent {
    val model: Value<Model>

    fun onMatchClicked()

    fun onDifferentClicked()

    data class Model(
        /** Who scanned your code. */
        val peer: VerifyComponent.Peer,
        /** 2 groups of 4 hex ("A7F3", "09C2"); the screen reader spells each character. */
        val checkCode: List<String>,
    )

    sealed interface Output {
        data object Matched : Output

        data object Different : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            peer: VerifyComponent.Peer,
            onOutput: (Output) -> Unit,
        ): ConfirmCodeComponent
    }
}
