package com.yet1other.bit.feature.tab.outbox

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.MessageKey

/**
 * C9 Outbox: the summary ("2 waiting · 1 failed" or "Nothing waiting"), one platform line, and a card per message
 * that waits: who it goes to, the text or "Photo · 800 KB", why it waits (with group progress), the time left, and
 * Cancel / Retry now (Delete / Send again once it failed). The failed count is the Outbox badge in the navigation
 * bar (TabComponent.Model.outboxFailed).
 *
 * The queue, retry and cancel come with M4 (store-and-forward, the 72 h time limit). Until then the Default shows
 * the empty state: own messages wait in their chat as Queued. [PreviewOutboxComponent] draws the design.
 */
interface OutboxComponent {
    val model: Value<Model>

    /** Cancel while it waits, Delete once it failed. */
    fun onCancelClicked(key: MessageKey)

    /** Retry now while it waits, Send again once it failed. */
    fun onRetryClicked(key: MessageKey)

    data class Model(
        /** Oldest first. Empty: "Nothing waiting" and the line that explains what waits here. */
        val items: List<Item>,
        val waiting: Int,
        val failed: Int,
    )

    data class Item(
        val key: MessageKey,
        val chat: ChatId,
        val name: String,
        /** One letter for a person, two for a group. */
        val initials: String,
        val colorIndex: Int?,
        val group: Boolean,
        val preview: Preview,
        val reason: Reason,
        /** Group delivery 0..1 for the progress bar; null for no bar. */
        val progress: Float?,
        val timeLeft: TimeLeft,
        val failed: Boolean,
    )

    sealed interface Preview {
        data class Text(val text: String) : Preview

        /** "Photo · 800 KB". */
        data class Photo(val bytes: Long) : Preview
    }

    /** Why it waits, or why it failed. [since] is the formatted clock ("13:05"). */
    sealed interface Reason {
        /** "Peer out of range since 13:05". */
        data class PeerOutOfRange(val since: String) : Reason

        /** "No peers nearby since 14:40". */
        data class NoPeersNearby(val since: String) : Reason

        /** "This photo goes when Sam is nearby.": photos and files go only over a direct link. */
        data object WaitsUntilNearby : Reason

        /** "Delivered to 3 of 7". */
        data class DeliveredTo(val delivered: Int, val members: Int) : Reason

        /** "Waiting for 7 members". */
        data class WaitingForMembers(val members: Int) : Reason

        /** "Failed: the Outbox time limit ended". */
        data object TimeLimitEnded : Reason

        /** "Not delivered to 4 members". */
        data class NotDeliveredTo(val members: Int) : Reason
    }

    sealed interface TimeLeft {
        /** "Fails in 70 h". */
        data class FailsIn(val hours: Int) : TimeLeft

        /** "Not delivered after 72 h". */
        data class NotDeliveredAfter(val hours: Int) : TimeLeft

        /** "Delivered to 3 of 7. The Outbox time limit ended". */
        data class PartlyDelivered(val delivered: Int, val members: Int) : TimeLeft
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext): OutboxComponent
    }
}
