package com.yet1other.bit.feature.tab.settings.page.chats

import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.tab.settings.dialog.choice.PreviewChoiceComponent
import com.yet1other.bit.feature.tab.settings.page.chats.ChatsAndMediaComponent.AutoDownload
import com.yet1other.bit.feature.tab.settings.page.chats.ChatsAndMediaComponent.Dialog
import com.yet1other.bit.feature.tab.settings.page.chats.ChatsAndMediaComponent.GroupHistory
import com.yet1other.bit.feature.tab.settings.page.chats.ChatsAndMediaComponent.LiveHistory
import com.yet1other.bit.feature.tab.settings.page.chats.ChatsAndMediaComponent.OutboxPeriod

/** For Compose previews and UI tests: the design's defaults. [dialog] opens one of the four choice dialogs. */
class PreviewChatsAndMediaComponent(dialog: DialogKind? = null) : ChatsAndMediaComponent {

    enum class DialogKind { GroupHistory, LiveHistory, OutboxPeriod, AutoDownload }

    private val state = MutableValue(
        ChatsAndMediaComponent.Model(
            groupHistory = GroupHistory.SevenDays,
            liveHistory = LiveHistory.ClearOnLeave,
            outboxPeriod = OutboxPeriod.Hours72,
            autoDownload = AutoDownload.PhotosAndFiles,
        ),
    )
    override val model: Value<ChatsAndMediaComponent.Model> = state

    private val dialogs = MutableValue(dialog?.let(::slot) ?: ChildSlot<Any, Dialog>())
    override val dialogSlot: Value<ChildSlot<*, Dialog>> = dialogs

    override fun onGroupHistoryClicked() = open(DialogKind.GroupHistory)
    override fun onLiveHistoryClicked() = open(DialogKind.LiveHistory)
    override fun onOutboxPeriodClicked() = open(DialogKind.OutboxPeriod)
    override fun onAutoDownloadClicked() = open(DialogKind.AutoDownload)
    override fun onBackClicked() = Unit

    override fun onDialogDismissed() {
        dialogs.value = ChildSlot()
    }

    private fun open(kind: DialogKind) {
        dialogs.value = slot(kind)
    }

    private fun slot(kind: DialogKind): ChildSlot<Any, Dialog> {
        val model = state.value
        val dialog = when (kind) {
            DialogKind.GroupHistory ->
                Dialog.GroupHistoryChoice(PreviewChoiceComponent(GroupHistory.entries, model.groupHistory))
            DialogKind.LiveHistory ->
                Dialog.LiveHistoryChoice(PreviewChoiceComponent(LiveHistory.entries, model.liveHistory))
            DialogKind.OutboxPeriod ->
                Dialog.OutboxPeriodChoice(PreviewChoiceComponent(OutboxPeriod.entries, model.outboxPeriod))
            DialogKind.AutoDownload ->
                Dialog.AutoDownloadChoice(PreviewChoiceComponent(AutoDownload.entries, model.autoDownload))
        }
        return ChildSlot(Child.Created(configuration = kind, instance = dialog))
    }
}
