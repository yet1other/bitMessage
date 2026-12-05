package com.yet1other.bit.feature.tab.settings.page.network

import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.settings.dialog.choice.PreviewChoiceComponent
import com.yet1other.bit.feature.tab.settings.dialog.confirm.PreviewConfirmComponent
import com.yet1other.bit.feature.tab.settings.page.PeerItem
import com.yet1other.bit.feature.tab.settings.page.network.NetworkComponent.BatteryMode
import com.yet1other.bit.feature.tab.settings.page.network.NetworkComponent.Dialog
import kotlinx.datetime.LocalDate

/**
 * For Compose previews and UI tests: mesh and fast transfer on, Balanced, Sam and Mariam paired. [dialog] opens one
 * of the design's dialogs; [bluetoothMesh] false draws the mesh off.
 */
class PreviewNetworkComponent(
    bluetoothMesh: Boolean = true,
    dialog: DialogKind? = null,
) : NetworkComponent {

    enum class DialogKind { MeshOff, Unpair, Battery }

    private val sam = PeerItem(ChatId(2), "Sam K.", "S", 5, LocalDate(2026, 11, 12))

    private val state = MutableValue(
        NetworkComponent.Model(
            bluetoothMesh = bluetoothMesh,
            fastTransfer = true,
            battery = BatteryMode.Balanced,
            paired = listOf(sam, PeerItem(ChatId(1), "Mariam Beridze", "M", 0, LocalDate(2026, 11, 3))),
        ),
    )
    override val model: Value<NetworkComponent.Model> = state

    private val dialogs = MutableValue(dialog?.let(::slot) ?: ChildSlot<Any, Dialog>())
    override val dialogSlot: Value<ChildSlot<*, Dialog>> = dialogs

    override fun onBluetoothMeshToggled() {
        if (state.value.bluetoothMesh) {
            dialogs.value = slot(DialogKind.MeshOff)
        } else {
            state.value = state.value.copy(bluetoothMesh = true)
        }
    }

    override fun onFastTransferToggled() {
        state.value = state.value.copy(fastTransfer = !state.value.fastTransfer)
    }

    override fun onBatteryModeClicked() {
        dialogs.value = slot(DialogKind.Battery)
    }

    override fun onUnpairClicked(chat: ChatId) {
        dialogs.value = slot(DialogKind.Unpair)
    }

    override fun onBackClicked() = Unit

    override fun onDialogDismissed() {
        dialogs.value = ChildSlot()
    }

    private fun slot(kind: DialogKind): ChildSlot<Any, Dialog> {
        val dialog = when (kind) {
            DialogKind.MeshOff -> Dialog.MeshOff(PreviewConfirmComponent())
            DialogKind.Unpair -> Dialog.Unpair(sam, PreviewConfirmComponent())
            DialogKind.Battery ->
                Dialog.BatteryChoice(PreviewChoiceComponent(BatteryMode.entries, state.value.battery))
        }
        return ChildSlot(Child.Created(configuration = kind, instance = dialog))
    }
}
