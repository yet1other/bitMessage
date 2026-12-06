package com.yet1other.bit.feature.profile.page.verify

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.profile.page.verify.dialog.confirm.ConfirmCodeComponent

/**
 * Verify a peer (Profile.dc.html scan states, Flow-verify, ADR-013): the mutual scan (Scan code / My code), the
 * camera permission, the safety number to compare, waiting for the peer with the check code, the confirm dialog on
 * the scanned phone, and the results with their actions.
 *
 * Beyond the code (M5: `VerificationService`, QR every 30 s, check code, safety number, LINK_BIND). No Default;
 * [PreviewVerifyComponent] walks the flow. "Scan any" (a QR code from Settings or People, no peer yet) is not here:
 * this page always verifies one chat's peer.
 */
interface VerifyComponent {
    val model: Value<Model>

    /** [Dialog.ConfirmCode] opens when the peer scanned your code. */
    val dialogSlot: Value<ChildSlot<*, Dialog>>

    /** close in the top bar ("Close"). */
    fun onCloseClicked()

    /** The segmented button on [Step.Scan] and [Step.MyCode]. */
    fun onMethodSelected(method: Method)

    /** "Compare safety number instead" under the camera. */
    fun onCompareClicked()

    /** The camera found a QR code; [text] is what it holds. */
    fun onCodeScanned(text: String)

    /** The answer to the system camera permission dialog. */
    fun onCameraResult(granted: Boolean)

    fun onActionClicked(action: VerifyAction)

    data class Model(
        val peer: Peer,
        val step: Step,
        /** The buttons under the step, primary first; Block in the error colour. */
        val actions: List<VerifyAction>,
    )

    /** The peer being verified: name, colour and the start of the fingerprint ("7C41 E0B2 …"). */
    data class Peer(
        val nickname: String?,
        val code: String,
        val initial: String,
        val colorIndex: Int?,
        /** The first 2 fingerprint groups. */
        val fingerprintStart: List<String>,
    )

    sealed interface Step {
        /** Title "Verify Sam": the camera ("Point the camera at Sam's QR code.") and the compare link. */
        data class Scan(val camera: Camera) : Step

        /**
         * Title "My QR code": your QR ("Friends scan this code to verify you.", "The code changes every 30 seconds.")
         * and your fingerprint in 8 groups.
         */
        data class MyCode(val qrText: String, val fingerprint: List<String>) : Step

        /**
         * Title "Compare safety number": "Compare this number with Sam. It is the same on both phones.", 12 groups of
         * 5 digits ("Read them aloud in turns.").
         */
        data class Compare(val safetyNumber: List<String>) : Step

        /** "Show this code to Sam:", the check code (2 groups of 4 hex), "Waiting for Sam to confirm…". */
        data class Waiting(val checkCode: List<String>) : Step

        data class Result(val result: VerifyResult) : Step
    }

    enum class Camera {
        /** The system permission dialog is up ("Scan a friend's QR code to verify them."). */
        Asking,
        Allowed,

        /** Refused: the camera area explains and offers the system settings (the UI opens them). */
        Refused,
    }

    enum class Method { ScanCode, MyCode }

    enum class VerifyResult {
        /** verified: "You and Sam verified each other." */
        VerifiedEachOther,

        /** gpp_bad: "Not verified. Sam saw a different code. This may not be Sam's phone." */
        TheySawDifferentCode,

        /** gpp_bad: "Not verified. The codes are different. This may not be Sam's phone." */
        CodesDifferent,

        /** verified: "You verified Sam. Sam must also tap They match on Sam's phone." */
        YouVerified,

        /** error: "The codes do not match. This may not be Sam's phone." */
        Mismatch,
    }

    enum class VerifyAction {
        TheyMatch,
        TheyDoNotMatch,
        TryAgain,
        ShowMyCodeAgain,
        Cancel,
        Done,

        /** "Message Sam". */
        MessagePeer,

        /** "Block Sam", error colour. */
        BlockPeer,
    }

    sealed interface Dialog {
        class ConfirmCode(val component: ConfirmCodeComponent) : Dialog
    }

    sealed interface Output {
        /** Close, Cancel or Done. */
        data object Closed : Output

        /** Message Sam. */
        data object OpenChat : Output

        /** Block Sam: the profile asks to confirm. */
        data object Block : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, chat: ChatId, onOutput: (Output) -> Unit): VerifyComponent
    }
}
