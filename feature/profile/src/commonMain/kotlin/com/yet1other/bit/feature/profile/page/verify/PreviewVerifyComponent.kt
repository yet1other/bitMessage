package com.yet1other.bit.feature.profile.page.verify

import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent.Camera
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent.Dialog
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent.Method
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent.Output
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent.Step
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent.VerifyAction
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent.VerifyResult
import com.yet1other.bit.feature.profile.page.verify.dialog.confirm.ConfirmCodeComponent
import com.yet1other.bit.feature.profile.page.verify.dialog.confirm.PreviewConfirmCodeComponent
import com.yet1other.bit.feature.profile.previewSlot

/**
 * For Compose previews and UI tests: verifying Sam K. [state] is a frame of Profile.dc.html; the intents walk the
 * flow (a scan waits for Sam, "They match" verifies, the confirm dialog answers on the scanned phone).
 */
class PreviewVerifyComponent(
    state: State = State.Scan,
    private val onOutput: (Output) -> Unit = {},
) : VerifyComponent {

    /** The design's verification frames. */
    enum class State {
        Scan, CameraPermission, CameraRefused, MyCode, Compare, Waiting,

        /** My code is up and Sam scanned it: the confirm dialog. */
        ScannedConfirm,
        SuccessScan, ScanDifferent, ScannedDifferent, SuccessCompare, Mismatch,
    }

    private val current = MutableValue(VerifyComponent.Model(SAM, stepOf(state), emptyList()).withActions())
    override val model: Value<VerifyComponent.Model> = current

    private val dialogs = MutableValue<ChildSlot<Any, Dialog>>(ChildSlot())
    override val dialogSlot: Value<ChildSlot<*, Dialog>> = dialogs

    init {
        if (state == State.ScannedConfirm) openConfirm()
    }

    override fun onCloseClicked() = onOutput(Output.Closed)

    override fun onMethodSelected(method: Method) =
        go(
            when (method) {
                Method.ScanCode -> Step.Scan(Camera.Allowed)
                Method.MyCode -> MY_CODE
            },
        )

    override fun onCompareClicked() = go(Step.Compare(SAFETY_NUMBER))

    override fun onCodeScanned(text: String) {
        if (current.value.step is Step.Scan) go(Step.Waiting(CHECK_CODE))
    }

    override fun onCameraResult(granted: Boolean) {
        if (current.value.step is Step.Scan) go(Step.Scan(if (granted) Camera.Allowed else Camera.Refused))
    }

    override fun onActionClicked(action: VerifyAction) {
        when (action) {
            VerifyAction.TheyMatch -> go(Step.Result(VerifyResult.YouVerified))
            VerifyAction.TheyDoNotMatch -> go(Step.Result(VerifyResult.Mismatch))
            VerifyAction.TryAgain -> go(Step.Scan(Camera.Allowed))
            VerifyAction.ShowMyCodeAgain -> go(MY_CODE)
            VerifyAction.Cancel, VerifyAction.Done -> onOutput(Output.Closed)
            VerifyAction.MessagePeer -> onOutput(Output.OpenChat)
            VerifyAction.BlockPeer -> onOutput(Output.Block)
        }
    }

    private fun openConfirm() {
        val confirm = PreviewConfirmCodeComponent(SAM) { output ->
            dialogs.value = ChildSlot()
            go(
                Step.Result(
                    when (output) {
                        ConfirmCodeComponent.Output.Matched -> VerifyResult.VerifiedEachOther
                        ConfirmCodeComponent.Output.Different -> VerifyResult.CodesDifferent
                    },
                ),
            )
        }
        dialogs.value = previewSlot(Dialog.ConfirmCode(confirm))
    }

    private fun go(step: Step) {
        current.value = current.value.copy(step = step).withActions()
    }

    companion object {
        val SAM: VerifyComponent.Peer = VerifyComponent.Peer(
            nickname = "Sam K.",
            code = "7C41",
            initial = "S",
            colorIndex = 5,
            fingerprintStart = listOf("7C41", "E0B2"),
        )

        val CHECK_CODE: List<String> = listOf("A7F3", "09C2")

        val SAFETY_NUMBER: List<String> = listOf(
            "37281", "04619", "88213", "59034", "12877", "60452",
            "93310", "47586", "21094", "75638", "04129", "66371",
        )

        /** Your own code: Ruslan's fingerprint. */
        private val MY_CODE: Step.MyCode = Step.MyCode(
            qrText = "bitmessage:fp:3f2a",
            fingerprint = listOf("3F2A", "9C1E", "77B0", "D45A", "0E8C", "21F7", "B9A3", "6D0C"),
        )

        private fun stepOf(state: State): Step =
            when (state) {
                State.Scan -> Step.Scan(Camera.Allowed)
                State.CameraPermission -> Step.Scan(Camera.Asking)
                State.CameraRefused -> Step.Scan(Camera.Refused)
                State.MyCode, State.ScannedConfirm -> MY_CODE
                State.Compare -> Step.Compare(SAFETY_NUMBER)
                State.Waiting -> Step.Waiting(CHECK_CODE)
                State.SuccessScan -> Step.Result(VerifyResult.VerifiedEachOther)
                State.ScanDifferent -> Step.Result(VerifyResult.TheySawDifferentCode)
                State.ScannedDifferent -> Step.Result(VerifyResult.CodesDifferent)
                State.SuccessCompare -> Step.Result(VerifyResult.YouVerified)
                State.Mismatch -> Step.Result(VerifyResult.Mismatch)
            }

        /** The design's buttons for each step. */
        private fun VerifyComponent.Model.withActions(): VerifyComponent.Model =
            copy(
                actions = when (val now = step) {
                    is Step.Scan, is Step.MyCode -> emptyList()
                    is Step.Compare -> listOf(VerifyAction.TheyMatch, VerifyAction.TheyDoNotMatch)
                    is Step.Waiting -> listOf(VerifyAction.Cancel)
                    is Step.Result -> when (now.result) {
                        VerifyResult.VerifiedEachOther, VerifyResult.YouVerified ->
                            listOf(VerifyAction.Done, VerifyAction.MessagePeer)
                        VerifyResult.TheySawDifferentCode, VerifyResult.Mismatch ->
                            listOf(VerifyAction.TryAgain, VerifyAction.Cancel, VerifyAction.BlockPeer)
                        VerifyResult.CodesDifferent ->
                            listOf(VerifyAction.ShowMyCodeAgain, VerifyAction.Cancel, VerifyAction.BlockPeer)
                    }
                },
            )
    }
}
