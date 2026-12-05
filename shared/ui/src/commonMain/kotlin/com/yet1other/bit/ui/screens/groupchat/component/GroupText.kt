package com.yet1other.bit.ui.screens.groupchat.component

import androidx.compose.runtime.Composable
import com.yet1other.bit.feature.groupchat.GroupComponent.Delivery
import com.yet1other.bit.feature.groupchat.GroupComponent.GroupEvent
import com.yet1other.bit.feature.groupchat.GroupComponent.Reach
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_decimal_separator
import com.yet1other.bit.resources.group_delivery_failed
import com.yet1other.bit.resources.group_delivery_partial
import com.yet1other.bit.resources.group_delivery_waiting
import com.yet1other.bit.resources.group_event_added
import com.yet1other.bit.resources.group_event_left
import com.yet1other.bit.resources.group_event_out_of_range_many
import com.yet1other.bit.resources.group_event_out_of_range_one
import com.yet1other.bit.resources.group_event_removed
import com.yet1other.bit.resources.group_event_renamed
import com.yet1other.bit.resources.group_event_you_added
import com.yet1other.bit.resources.group_event_you_left_area
import com.yet1other.bit.resources.group_event_you_removed
import com.yet1other.bit.resources.group_event_you_renamed
import com.yet1other.bit.resources.group_in_area
import com.yet1other.bit.resources.group_out_of_range
import com.yet1other.bit.resources.group_size_kb
import com.yet1other.bit.resources.group_size_mb
import com.yet1other.bit.resources.group_size_progress_kb
import com.yet1other.bit.resources.group_size_progress_mb
import com.yet1other.bit.resources.group_status_delivered
import com.yet1other.bit.resources.group_status_failed
import com.yet1other.bit.resources.group_status_queued
import com.yet1other.bit.resources.group_status_sending
import com.yet1other.bit.resources.group_status_sent
import com.yet1other.bit.resources.ic_edit
import com.yet1other.bit.resources.ic_error
import com.yet1other.bit.resources.ic_link_off
import com.yet1other.bit.resources.ic_logout
import com.yet1other.bit.resources.ic_person_add
import com.yet1other.bit.resources.ic_person_remove
import com.yet1other.bit.resources.ic_radar
import com.yet1other.bit.resources.ic_status_delivered
import com.yet1other.bit.resources.ic_status_queued
import com.yet1other.bit.resources.ic_status_sending
import com.yet1other.bit.resources.ic_status_sent
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

/*
 * Words the group screen builds from the Model: reach, delivery notes, system lines and sizes. Formatting lives in
 * the UI because it follows the app language.
 */

/** "4 in area" or "Out of range". */
@Composable
internal fun groupReachText(reach: Reach): String = when (reach) {
    is Reach.InArea -> stringResource(Res.string.group_in_area, reach.count)
    Reach.OutOfRange -> stringResource(Res.string.group_out_of_range)
}

internal fun groupReachIcon(reach: Reach): DrawableResource = when (reach) {
    is Reach.InArea -> Res.drawable.ic_radar
    Reach.OutOfRange -> Res.drawable.ic_link_off
}

/** The status icon map (13-ui-coverage): schedule, check, outbox, done_all, error. */
internal fun deliveryIcon(status: Delivery.Status): DrawableResource = when (status) {
    Delivery.Status.Sending -> Res.drawable.ic_status_sending
    Delivery.Status.Sent -> Res.drawable.ic_status_sent
    Delivery.Status.Queued -> Res.drawable.ic_status_queued
    Delivery.Status.Delivered -> Res.drawable.ic_status_delivered
    Delivery.Status.Failed -> Res.drawable.ic_error
}

/** "Queued", "Delivered": the status word for screen readers. */
@Composable
internal fun deliveryStatusText(status: Delivery.Status): String = stringResource(
    when (status) {
        Delivery.Status.Sending -> Res.string.group_status_sending
        Delivery.Status.Sent -> Res.string.group_status_sent
        Delivery.Status.Queued -> Res.string.group_status_queued
        Delivery.Status.Delivered -> Res.string.group_status_delivered
        Delivery.Status.Failed -> Res.string.group_status_failed
    },
)

/**
 * The note under an own bubble: "Waiting for 7 members", "Delivered to 1 of 7", "Not delivered to 6 members";
 * null when the bubble needs none.
 */
@Composable
internal fun deliveryNoteText(delivery: Delivery): String? = when (delivery.status) {
    Delivery.Status.Queued ->
        if (delivery.delivered == 0) {
            pluralStringResource(Res.plurals.group_delivery_waiting, delivery.members, delivery.members)
        } else {
            stringResource(Res.string.group_delivery_partial, delivery.delivered, delivery.members)
        }
    Delivery.Status.Failed -> {
        val missing = (delivery.members - delivery.delivered).coerceAtLeast(1)
        pluralStringResource(Res.plurals.group_delivery_failed, missing, missing)
    }
    else -> null
}

/** "Delivered" or "Queued. Delivered to 1 of 7": the delivery part of an own bubble's label. */
@Composable
internal fun deliveryDescription(delivery: Delivery): String {
    val status = deliveryStatusText(delivery.status)
    val note = deliveryNoteText(delivery)
    return if (note == null) status else "$status. $note"
}

@Composable
internal fun groupEventText(event: GroupEvent): String = when (event) {
    is GroupEvent.WentOutOfRange ->
        if (event.others == 0) {
            stringResource(Res.string.group_event_out_of_range_one, event.first)
        } else {
            pluralStringResource(Res.plurals.group_event_out_of_range_many, event.others, event.first, event.others)
        }
    is GroupEvent.YouLeftArea -> stringResource(Res.string.group_event_you_left_area, event.time)
    is GroupEvent.MemberAdded -> event.by?.let { stringResource(Res.string.group_event_added, it, event.member) }
        ?: stringResource(Res.string.group_event_you_added, event.member)
    is GroupEvent.MemberLeft -> stringResource(Res.string.group_event_left, event.member)
    is GroupEvent.MemberRemoved -> event.by?.let { stringResource(Res.string.group_event_removed, it, event.member) }
        ?: stringResource(Res.string.group_event_you_removed, event.member)
    is GroupEvent.Renamed -> event.by?.let { stringResource(Res.string.group_event_renamed, it, event.name) }
        ?: stringResource(Res.string.group_event_you_renamed, event.name)
}

internal fun groupEventIcon(event: GroupEvent): DrawableResource = when (event) {
    is GroupEvent.WentOutOfRange, is GroupEvent.YouLeftArea -> Res.drawable.ic_link_off
    is GroupEvent.MemberAdded -> Res.drawable.ic_person_add
    is GroupEvent.MemberLeft -> Res.drawable.ic_logout
    is GroupEvent.MemberRemoved -> Res.drawable.ic_person_remove
    is GroupEvent.Renamed -> Res.drawable.ic_edit
}

/** "840 KB", "2.4 MB", "18 MB" (decimal units, one decimal below 10). */
@Composable
internal fun groupBytesText(bytes: Long): String {
    val megabytes = isMegabytes(bytes)
    val number = sizeNumber(bytes, megabytes, stringResource(Res.string.group_decimal_separator))
    return stringResource(if (megabytes) Res.string.group_size_mb else Res.string.group_size_kb, number)
}

/** "1.1 of 3.8 MB": the done part in the unit of the total. */
@Composable
internal fun groupBytesOfText(done: Long, total: Long): String {
    val megabytes = isMegabytes(total)
    val separator = stringResource(Res.string.group_decimal_separator)
    return stringResource(
        if (megabytes) Res.string.group_size_progress_mb else Res.string.group_size_progress_kb,
        sizeNumber(done, megabytes, separator),
        sizeNumber(total, megabytes, separator),
    )
}

private fun isMegabytes(bytes: Long): Boolean = bytes >= 999_500

private fun sizeNumber(bytes: Long, megabytes: Boolean, separator: String): String {
    val divisor = if (megabytes) 1_000_000.0 else 1_000.0
    val value = bytes.coerceAtLeast(0).toDouble() / divisor
    if (!megabytes || value >= 10.0) return value.roundToLong().coerceAtLeast(if (bytes > 0) 1 else 0).toString()
    val tenths = (value * 10).roundToLong()
    val whole = tenths / 10
    val fraction = tenths % 10
    return if (fraction == 0L) whole.toString() else "$whole$separator$fraction"
}
