package com.yet1other.bit.feature.chat.sheet.info

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.MessageKey
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.chat.MessageStatus
import com.yet1other.bit.feature.chat.Moment

/**
 * Message info sheet (Chat.dc.html "msg-info"): "Message info", the quoted text, then the rows Sent, Delivered,
 * Read, Transport and Path, each with its time or value.
 *
 * In the code (M2): the text, the side, the status and the one time the domain keeps per message ([Model.at]:
 * when it was written, or when it arrived). Beyond the code, filled only by [PreviewMessageInfoComponent]: the
 * time of each step ([Model.steps]; the domain keeps no per-status times, Read is M4), [Model.transport] and
 * [Model.path] (the bearer and hop count a message went by, M3).
 */
interface MessageInfoComponent {
    val model: Value<Model>

    /** The scrim, a swipe down or back. */
    fun onDismissed()

    data class Model(
        /** Null while loading, or once the message is gone. */
        val body: ChatComponent.Body?,
        val mine: Boolean,
        /** Own messages: how far it got. Null for the peer's. */
        val status: MessageStatus?,
        /** When it was written (own) or arrived (the peer's): "Today", "14:03". */
        val at: Moment?,
        /**
         * The design's rows with their times, in order (check Sent, done_all Delivered, visibility Read). Empty:
         * the times are not known; the UI shows one row for [status] (or "Received") at [at].
         */
        val steps: List<Step>,
        /** Transport row: bluetooth "Bluetooth mesh", wifi_tethering "Fast transfer". Null: no row. */
        val transport: ChatComponent.Transport?,
        /** Path row (route). Null: no row. */
        val path: Path?,
    )

    data class Step(val kind: StepKind, val at: Moment)

    enum class StepKind { Sent, Delivered, Read }

    sealed interface Path {
        /** "Direct". */
        data object Direct : Path

        /** "Via 2 hops". */
        data class ViaHops(val hops: Int) : Path
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            chat: ChatId,
            key: MessageKey,
            onDismissed: () -> Unit,
        ): MessageInfoComponent
    }
}
