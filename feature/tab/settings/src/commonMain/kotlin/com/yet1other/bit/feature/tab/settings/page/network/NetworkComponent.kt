package com.yet1other.bit.feature.tab.settings.page.network

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.settings.dialog.choice.ChoiceComponent
import com.yet1other.bit.feature.tab.settings.dialog.confirm.ConfirmComponent
import com.yet1other.bit.feature.tab.settings.page.PeerItem

/**
 * C10 Network: Bluetooth mesh (switch; turning it off asks first), Fast transfer (switch), Battery mode (choice
 * dialog), Paired devices with Unpair (asks first), and the pairing note. The title moves to the back-button line
 * when the page scrolls (UI state).
 *
 * Beyond the code: the mesh switch, fast transfer and battery modes come with M3 and M8, pairing with fast transfer.
 * There is no Default; the Settings list shows no Network row until then. [PreviewNetworkComponent] draws the design.
 */
interface NetworkComponent {
    val model: Value<Model>

    val dialogSlot: Value<ChildSlot<*, Dialog>>

    /** On: asks with [Dialog.MeshOff]. Off: turns the mesh on at once. */
    fun onBluetoothMeshToggled()

    fun onFastTransferToggled()

    fun onBatteryModeClicked()

    fun onUnpairClicked(chat: ChatId)

    fun onBackClicked()

    fun onDialogDismissed()

    data class Model(
        /** Off: "Off. The app cannot find peers." in the error colour. */
        val bluetoothMesh: Boolean,
        val fastTransfer: Boolean,
        val battery: BatteryMode,
        val paired: List<PeerItem>,
    )

    /** Balanced: peers in a few seconds. Battery saver: more slowly. Always on: fastest, most battery. */
    enum class BatteryMode { Balanced, BatterySaver, AlwaysOn }

    sealed interface Dialog {
        /** "Turn off Bluetooth mesh?" */
        class MeshOff(val component: ConfirmComponent) : Dialog

        /** "Unpair fast transfer with Sam?" */
        class Unpair(val peer: PeerItem, val component: ConfirmComponent) : Dialog

        class BatteryChoice(val component: ChoiceComponent<BatteryMode>) : Dialog
    }

    sealed interface Output {
        data object Back : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): NetworkComponent
    }
}
