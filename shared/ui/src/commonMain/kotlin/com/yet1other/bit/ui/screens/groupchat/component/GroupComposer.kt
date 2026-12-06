package com.yet1other.bit.ui.screens.groupchat.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yet1other.bit.feature.groupchat.GroupComponent.Composer
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_attach
import com.yet1other.bit.resources.group_composer_label
import com.yet1other.bit.resources.group_composer_out_of_range
import com.yet1other.bit.resources.group_composer_placeholder
import com.yet1other.bit.resources.group_counter_hint
import com.yet1other.bit.resources.group_counter_left
import com.yet1other.bit.resources.group_counter_over
import com.yet1other.bit.resources.group_counter_over_description
import com.yet1other.bit.resources.group_reply_cancel
import com.yet1other.bit.resources.group_send
import com.yet1other.bit.resources.group_voice_unavailable
import com.yet1other.bit.resources.group_you
import com.yet1other.bit.resources.ic_attach_file
import com.yet1other.bit.resources.ic_mic
import com.yet1other.bit.resources.ic_send
import com.yet1other.bit.ui.common.CircleIconButton
import com.yet1other.bit.ui.common.CircleIconButtonStyle
import com.yet1other.bit.ui.common.FloatingComposerBar
import com.yet1other.bit.ui.common.FloatingComposerField
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The group composer (Group.dc.html): Attach inside the field (off while no member is in range, with the line
 * "Text messages wait for members. Photos need members in range."), the reply preview, the field ("Message",
 * read as "Message to Camp B"), the counter from 80 % of the limit, and Send once there is text, else the mic
 * (voice notes after the beta: disabled unless [Composer.canRecordVoice]).
 */
@Composable
internal fun GroupComposer(
    groupName: String,
    composer: Composer,
    onTextChanged: (String) -> Unit,
    onSendClicked: () -> Unit,
    onAttachClicked: () -> Unit,
    onReplyCancelled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val you = stringResource(Res.string.group_you)
    val reply = composer.replyTo
    val counter = composer.counter
    FloatingComposerBar(
        modifier = modifier,
        actions = {
            if (composer.text.isNotBlank()) {
                CircleIconButton(
                    painter = painterResource(Res.drawable.ic_send),
                    contentDescription = stringResource(Res.string.group_send),
                    onClick = onSendClicked,
                    enabled = composer.canSend,
                    style = CircleIconButtonStyle.Filled,
                )
            } else {
                CircleIconButton(
                    painter = painterResource(Res.drawable.ic_mic),
                    contentDescription = stringResource(Res.string.group_voice_unavailable),
                    onClick = {},
                    enabled = composer.canRecordVoice,
                )
            }
        },
    ) {
        FloatingComposerField(
            value = composer.text,
            onValueChange = onTextChanged,
            placeholder = stringResource(Res.string.group_composer_placeholder),
            accessibilityLabel = stringResource(Res.string.group_composer_label, groupName),
            leading = {
                IconButton(
                    onClick = onAttachClicked,
                    enabled = composer.canAttach,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = colors.onSurfaceVariant),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_attach_file),
                        contentDescription = stringResource(Res.string.group_attach),
                        modifier = Modifier.size(AppTokens.Size.icon),
                    )
                }
            },
            top = if (!composer.canAttach || reply != null) {
                {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!composer.canAttach) {
                            Text(
                                text = stringResource(Res.string.group_composer_out_of_range),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        if (reply != null) {
                            ReplyPreview(
                                from = reply.from ?: you,
                                text = reply.text,
                                cancelLabel = stringResource(Res.string.group_reply_cancel),
                                onCancel = onReplyCancelled,
                            )
                        }
                    }
                }
            } else {
                null
            },
            bottom = if (counter != null) {
                { GroupCounter(counter) }
            } else {
                null
            },
        )
    }
}

/** "65 left", or "−9" with "Too long to send. Shorten it or send it in two parts." in the error colour. */
@Composable
private fun GroupCounter(counter: Int) {
    val over = counter < 0
    val hint = stringResource(Res.string.group_counter_hint)
    val left = stringResource(Res.string.group_counter_left, counter.coerceAtLeast(0))
    val count = if (over) stringResource(Res.string.group_counter_over, -counter) else left
    val description = if (over) {
        pluralStringResource(Res.plurals.group_counter_over_description, -counter, -counter)
    } else {
        left
    }
    // Announced when it appears, at 0 and when it goes over, not on every key (Limits board).
    val firstLeft = stringResource(Res.string.group_counter_left, remember { counter.coerceAtLeast(0) })
    val announcement = when {
        over -> hint
        counter == 0 -> left
        else -> firstLeft
    }
    ComposerCounter(
        count = count,
        countDescription = description,
        hint = if (over) hint else null,
        error = over,
        announcement = announcement,
    )
}
