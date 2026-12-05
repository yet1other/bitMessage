package com.yet1other.bit.ui.screens.chat.menu.message

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.chat.ChatComponent.Body
import com.yet1other.bit.feature.chat.QuickReaction
import com.yet1other.bit.feature.chat.menu.message.MessageMenuComponent
import com.yet1other.bit.feature.chat.menu.message.MessageMenuComponent.MessageAction
import com.yet1other.bit.feature.chat.menu.message.MessageMenuComponent.QuickChoice
import com.yet1other.bit.feature.chat.menu.message.PreviewMessageMenuComponent
import com.yet1other.bit.resources.*
import com.yet1other.bit.ui.common.AppMotion
import com.yet1other.bit.ui.common.FloatingBarDefaults
import com.yet1other.bit.ui.common.rememberAppMotion
import com.yet1other.bit.ui.screens.chat.component.BubbleDefaults
import com.yet1other.bit.ui.screens.chat.component.MessageBubble
import com.yet1other.bit.ui.screens.chat.component.emojiName
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The message menu (MsgMenu.dc.html, Msgact boards): a 32 % scrim, the pressed bubble lifted in place (103 %,
 * level 3), the quick reaction row above it ("+" opens the emoji picker) and the action list under it, both
 * on the bubble's side and kept inside the safe area. [anchor] is the bubble's bounds in this composable's
 * coordinates (the chat screen passes them); null centres the group. The reaction row and the list scale in
 * from the bubble's side (0.85 to 1); under reduce motion everything fades.
 *
 * Copy puts the text on the clipboard before it tells the component. The scrim, back and Escape dismiss.
 */
@Composable
internal fun MessageMenu(component: MessageMenuComponent, modifier: Modifier = Modifier, anchor: Rect? = null) {
    val model by component.model.subscribeAsState()
    val motion = rememberAppMotion()
    val colors = MaterialTheme.colorScheme
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    val mine = model.bubble.mine
    val paneTitle = stringResource(Res.string.chat_message_actions)
    val closeLabel = stringResource(Res.string.chat_menu_close)
    val insets = WindowInsets.safeDrawing

    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics { this.paneTitle = paneTitle }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape && event.type == KeyEventType.KeyUp) {
                    component.onDismissed()
                    true
                } else {
                    false
                }
            },
    ) {
        // Scrim (default effects in): dismisses on tap; screen readers get a "Close message actions" button.
        AnimatedVisibility(visibleState = visible, enter = fadeIn(motion.defaultEffects())) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.scrim.copy(alpha = AppTokens.Opacity.scrim))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = component::onDismissed,
                    )
                    .clearAndSetSemantics {
                        contentDescription = closeLabel
                        role = Role.Button
                        onClick { component.onDismissed(); true }
                    },
            )
        }
        MenuLayout(
            anchor = anchor,
            mine = mine,
            topInset = { insets.getTop(it) },
            bottomInset = { insets.getBottom(it) },
            reactions = if (model.reactions.isNotEmpty()) {
                {
                    AnimatedVisibility(visibleState = visible, enter = menuEnter(motion, mine, fromBelow = true)) {
                        ReactionPicker(
                            choices = model.reactions,
                            more = model.moreReactions,
                            onChoice = { component.onReactionClicked(it.reaction) },
                            onMore = component::onMoreReactionsClicked,
                        )
                    }
                }
            } else {
                null
            },
            bubble = {
                val lift = remember { Animatable(1f) }
                LaunchedEffect(motion.reduceMotion) {
                    if (motion.reduceMotion) lift.snapTo(1f) else lift.animateTo(1.03f, motion.fastSpatial())
                }
                val shape = BubbleDefaults.shape(mine, joined = false)
                MessageBubble(
                    body = model.bubble.body,
                    mine = mine,
                    time = model.bubble.time,
                    status = null,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = lift.value
                            scaleY = lift.value
                            transformOrigin = TransformOrigin(if (mine) 1f else 0f, 0.5f)
                        }
                        .shadow(AppTokens.Elevation.level3, shape)
                        .clearAndSetSemantics { },
                )
            },
            actions = {
                AnimatedVisibility(visibleState = visible, enter = menuEnter(motion, mine, fromBelow = false)) {
                    ActionList(
                        actions = model.actions,
                        onAction = { action ->
                            if (action == MessageAction.Copy) {
                                (model.bubble.body as? Body.Text)?.let { clipboard.setText(AnnotatedString(it.text)) }
                            }
                            component.onActionClicked(action)
                        },
                    )
                }
            },
        )
    }
}

/** Scale 0.85 to 1 from the bubble's side (the corner that touches the bubble), with a fade. */
private fun menuEnter(motion: AppMotion, mine: Boolean, fromBelow: Boolean) =
    if (motion.reduceMotion) {
        motion.menuEnter()
    } else {
        scaleIn(
            animationSpec = motion.fastSpatial(),
            initialScale = 0.85f,
            transformOrigin = TransformOrigin(if (mine) 1f else 0f, if (fromBelow) 1f else 0f),
        ) + fadeIn(motion.fastEffects())
    }

/**
 * Places the reaction row, the bubble and the action list in a column, 8 dp apart, on the bubble's side with
 * 16 dp margins. The bubble stays at [anchor] when the group fits between the insets; otherwise the group moves
 * just enough to fit.
 */
@Composable
private fun MenuLayout(
    anchor: Rect?,
    mine: Boolean,
    topInset: (Density) -> Int,
    bottomInset: (Density) -> Int,
    reactions: (@Composable () -> Unit)?,
    bubble: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            Box { reactions?.invoke() }
            Box { bubble() }
            Box { actions() }
        },
    ) { measurables, constraints ->
        val margin = 16.dp.roundToPx()
        val gap = 8.dp.roundToPx()
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val child = Constraints(maxWidth = (width - margin * 2).coerceAtLeast(0), maxHeight = height)
        val (reactionRow, lifted, list) = measurables.map { it.measure(child) }
        val above = if (reactionRow.height > 0) reactionRow.height + gap else 0
        val total = above + lifted.height + gap + list.height
        val minTop = topInset(this) + gap
        val maxTop = (height - bottomInset(this) - gap - total).coerceAtLeast(minTop)
        val desired = anchor?.let { (it.top - above).roundToInt() } ?: ((height - total) / 2)
        val top = desired.coerceIn(minTop, maxTop)
        fun xOf(w: Int, bubbleX: Int?): Int {
            val fallback = if (mine) width - margin - w else margin
            return when {
                bubbleX == null -> fallback
                mine -> (bubbleX - w).coerceIn(margin, (width - margin - w).coerceAtLeast(margin))
                else -> bubbleX.coerceIn(margin, (width - margin - w).coerceAtLeast(margin))
            }
        }
        val edge = anchor?.let { (if (mine) it.right else it.left).roundToInt() }
        layout(width, height) {
            reactionRow.place(xOf(reactionRow.width, edge), top)
            lifted.place(xOf(lifted.width, edge), top + above)
            list.place(xOf(list.width, edge), top + above + lifted.height + gap)
        }
    }
}

/** The quick six in protocol order, then "+" (add_reaction). Yours sit on secondary-container. */
@Composable
private fun ReactionPicker(
    choices: List<QuickChoice>,
    more: Boolean,
    onChoice: (QuickChoice) -> Unit,
    onMore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = FloatingBarDefaults.containerColor,
        contentColor = colors.onSurface,
        shadowElevation = AppTokens.Elevation.level2,
        border = FloatingBarDefaults.border(),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            choices.forEach { choice ->
                val name = emojiName(choice.reaction.emoji)
                val label = if (choice.mine) {
                    stringResource(Res.string.chat_menu_remove_reaction, name)
                } else {
                    stringResource(Res.string.chat_menu_react, name)
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = AppTokens.Size.touchTarget, minHeight = AppTokens.Size.touchTarget)
                        .clip(CircleShape)
                        .background(if (choice.mine) colors.secondaryContainer else Color.Transparent)
                        .clickable(role = Role.Button, onClick = { onChoice(choice) })
                        .clearAndSetSemantics {
                            contentDescription = label
                            role = Role.Button
                            onClick { onChoice(choice); true }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(choice.reaction.emoji, style = MaterialTheme.typography.headlineMedium)
                }
            }
            if (more) {
                val label = stringResource(Res.string.chat_menu_more_reactions)
                Box(
                    modifier = Modifier
                        .size(AppTokens.Size.touchTarget)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = null, onClick = onMore)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(Res.drawable.ic_add_reaction),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(AppTokens.Size.icon),
                    )
                }
            }
        }
    }
}

/** Reply, Copy, Forward, Info, Delete on this phone (error colour), Select: 48 dp rows, icon and body-large. */
@Composable
private fun ActionList(actions: List<MessageAction>, onAction: (MessageAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(AppTokens.Corner.large),
        color = FloatingBarDefaults.containerColor,
        contentColor = colors.onSurface,
        shadowElevation = AppTokens.Elevation.level2,
        border = FloatingBarDefaults.border(),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 232.dp)
                .width(IntrinsicSize.Max)
                .padding(vertical = 8.dp),
        ) {
            actions.forEach { action ->
                val (icon, text) = action.visual()
                val danger = action == MessageAction.Delete
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppTokens.Size.touchTarget)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(),
                            role = Role.Button,
                            onClick = { onAction(action) },
                        )
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (danger) colors.error else colors.onSurfaceVariant
                    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(AppTokens.Size.icon))
                    Text(
                        stringResource(text),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (danger) colors.error else colors.onSurface,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

private fun MessageAction.visual(): Pair<DrawableResource, StringResource> = when (this) {
    MessageAction.Reply -> Res.drawable.ic_reply to Res.string.chat_action_reply
    MessageAction.Copy -> Res.drawable.ic_content_copy to Res.string.chat_copy
    MessageAction.Forward -> Res.drawable.ic_forward to Res.string.chat_forward
    MessageAction.Info -> Res.drawable.ic_info to Res.string.chat_action_info
    MessageAction.Delete -> Res.drawable.ic_delete to Res.string.chat_delete_on_phone
    MessageAction.Select -> Res.drawable.ic_check_circle to Res.string.chat_action_select
}

@Composable
private fun MessageMenuPreview(component: MessageMenuComponent, dark: Boolean) {
    AppTheme(darkTheme = dark) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            MessageMenu(component)
        }
    }
}

private val PreviewBubble = MessageMenuComponent.Bubble(Body.Text("Battery at 40%. I stay near the tent."), "14:05", mine = false)

@Preview
@Composable
private fun MessageMenuLightPreview() = MessageMenuPreview(PreviewMessageMenuComponent(PreviewBubble, mine = emptySet()), dark = false)

@Preview
@Composable
private fun MessageMenuDarkPreview() = MessageMenuPreview(PreviewMessageMenuComponent(PreviewBubble, mine = emptySet()), dark = true)

@Preview
@Composable
private fun MessageMenuReactedPreview() =
    MessageMenuPreview(PreviewMessageMenuComponent(PreviewBubble, mine = setOf(QuickReaction.FoldedHands)), dark = false)

@Preview
@Composable
private fun MessageMenuOwnPreview() = MessageMenuPreview(
    PreviewMessageMenuComponent(
        MessageMenuComponent.Bubble(Body.Text("Good. Meet at the north gate at 18:00"), "14:07", mine = true),
        mine = emptySet(),
    ),
    dark = true,
)
