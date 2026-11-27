package com.yet1other.bit.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yet1other.bit.domain.chat.DeliveryStatus
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_status_delivered
import com.yet1other.bit.resources.ic_status_queued
import com.yet1other.bit.resources.ic_status_sending
import com.yet1other.bit.resources.ic_status_sent
import com.yet1other.bit.resources.status_delivered
import com.yet1other.bit.resources.status_queued
import com.yet1other.bit.resources.status_sending
import com.yet1other.bit.resources.status_sent
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** One icon and one label per status (13-ui-coverage.md): a new status does not compile until it has both. */
private fun DeliveryStatus.icon(): DrawableResource = when (this) {
    DeliveryStatus.Queued -> Res.drawable.ic_status_queued
    DeliveryStatus.Sending -> Res.drawable.ic_status_sending
    DeliveryStatus.Sent -> Res.drawable.ic_status_sent
    DeliveryStatus.Delivered -> Res.drawable.ic_status_delivered
}

fun DeliveryStatus.label(): StringResource = when (this) {
    DeliveryStatus.Queued -> Res.string.status_queued
    DeliveryStatus.Sending -> Res.string.status_sending
    DeliveryStatus.Sent -> Res.string.status_sent
    DeliveryStatus.Delivered -> Res.string.status_delivered
}

/** The screen-reader label is the status name. */
@Composable
fun DeliveryStatusIcon(
    status: DeliveryStatus,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = painterResource(status.icon()),
        contentDescription = stringResource(status.label()),
        modifier = modifier.size(size),
        tint = tint,
    )
}
