package com.yet1other.bit.ui.screens.groupchat.component

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.unit.dp
import com.yet1other.bit.feature.groupchat.GroupComponent.Delivery
import com.yet1other.bit.feature.groupchat.GroupComponent.Message
import com.yet1other.bit.feature.groupchat.GroupComponent.Tile
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.IdentityColors
import com.yet1other.bit.resources.LocalDarkTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_album_description
import com.yet1other.bit.resources.group_album_downloaded
import com.yet1other.bit.resources.group_album_more
import com.yet1other.bit.resources.group_album_own_description
import com.yet1other.bit.resources.group_album_photos
import com.yet1other.bit.resources.group_album_waiting
import com.yet1other.bit.resources.group_message_actions
import com.yet1other.bit.resources.group_photo_cancel
import com.yet1other.bit.resources.group_photo_cancel_numbered
import com.yet1other.bit.resources.group_photo_download
import com.yet1other.bit.resources.group_photo_open
import com.yet1other.bit.resources.group_photo_retry
import com.yet1other.bit.resources.group_photo_retry_numbered
import com.yet1other.bit.resources.ic_close
import com.yet1other.bit.resources.ic_download
import com.yet1other.bit.resources.ic_error
import com.yet1other.bit.resources.ic_outbox
import com.yet1other.bit.ui.common.rememberAppMotion
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Album grid sizes (Album.dc.html): 264 dp wide, 2 dp gaps. */
private object AlbumDefaults {
    val Gap = 2.dp
    val HalfTile = 131.dp
    val ThirdRow = 100.dp
    const val SingleMinHeight = 120f
    const val SingleMaxHeight = 320f
}

/**
 * A group album (C3/C4 media grid): 1 photo at its ratio (120-320 dp high), 2 side by side, 3 with the first
 * spanning two rows, 4 and more as 2 x 2 with "+N" on the 4th. Coloured tiles stand in for photos until the app
 * loads images. Tiles: done (open), queued (outbox badge), not downloaded (blurred preview, download chip),
 * downloading (progress ring with Cancel, "1.1 of 3.8 MB"), failed (Retry). The time pill sits bottom-end with
 * the delivery icon on own albums.
 *
 * Screen readers get one element ("3 photos from Ana, 2.4 MB. 1 downloaded. 14:25") with an action per tile
 * and [extraActions] (Reply); long press opens the message actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupAlbum(
    album: Message.Album,
    onOpen: (index: Int) -> Unit,
    onDownload: (index: Int) -> Unit,
    onCancel: (index: Int) -> Unit,
    onRetry: (index: Int) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    extraActions: List<CustomAccessibilityAction> = emptyList(),
) {
    val mine = album.sender == null
    val count = album.tiles.size
    val shown = album.tiles.take(4)
    val description = albumDescription(album)
    val actionsLabel = stringResource(Res.string.group_message_actions)
    val tileActions = shown.mapNotNull { tile -> tileAction(tile, onOpen, onDownload, onCancel, onRetry) }
    val firstReady = shown.firstOrNull { it.state is Tile.State.Done || it.state is Tile.State.Queued }
    val openLabel = stringResource(Res.string.group_photo_open, (firstReady?.index ?: 0) + 1)
    Box(
        modifier = modifier
            .width(GroupBubbleDefaults.MediaWidth)
            .clip(GroupBubbleDefaults.albumShape(mine))
            .clearAndSetSemantics {
                contentDescription = description
                customActions = tileActions + extraActions
                firstReady?.let { first ->
                    onClick(label = openLabel) {
                        onOpen(first.index)
                        true
                    }
                }
                onLongClick(label = actionsLabel) {
                    onLongPress()
                    true
                }
            },
    ) {
        val tile: @Composable (Int, Modifier) -> Unit = { position, tileModifier ->
            val item = shown[position]
            val more = position == 3 && count > 4
            AlbumTile(
                tile = item,
                moreCount = if (more) count - 3 else 0,
                onClick = {
                    when (item.state) {
                        is Tile.State.Preview -> onDownload(item.index)
                        Tile.State.Done, Tile.State.Queued -> onOpen(item.index)
                        else -> Unit
                    }
                },
                onLongPress = onLongPress,
                onCancel = { onCancel(item.index) },
                onRetry = { onRetry(item.index) },
                modifier = tileModifier,
            )
        }
        when (shown.size) {
            0 -> Unit
            1 -> {
                val ratio = shown[0].picture.aspectRatio.takeIf { it > 0f } ?: 1f
                val height = (GroupBubbleDefaults.MediaWidth.value / ratio)
                    .coerceIn(AlbumDefaults.SingleMinHeight, AlbumDefaults.SingleMaxHeight)
                tile(0, Modifier.fillMaxWidth().height(height.dp))
            }
            2 -> Row(horizontalArrangement = Arrangement.spacedBy(AlbumDefaults.Gap)) {
                tile(0, Modifier.weight(1f).height(AlbumDefaults.HalfTile))
                tile(1, Modifier.weight(1f).height(AlbumDefaults.HalfTile))
            }
            3 -> Row(horizontalArrangement = Arrangement.spacedBy(AlbumDefaults.Gap)) {
                tile(0, Modifier.weight(1f).height(AlbumDefaults.ThirdRow * 2 + AlbumDefaults.Gap))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AlbumDefaults.Gap)) {
                    tile(1, Modifier.fillMaxWidth().height(AlbumDefaults.ThirdRow))
                    tile(2, Modifier.fillMaxWidth().height(AlbumDefaults.ThirdRow))
                }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(AlbumDefaults.Gap)) {
                Row(horizontalArrangement = Arrangement.spacedBy(AlbumDefaults.Gap)) {
                    tile(0, Modifier.weight(1f).height(AlbumDefaults.HalfTile))
                    tile(1, Modifier.weight(1f).height(AlbumDefaults.HalfTile))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AlbumDefaults.Gap)) {
                    tile(2, Modifier.weight(1f).height(AlbumDefaults.HalfTile))
                    tile(3, Modifier.weight(1f).height(AlbumDefaults.HalfTile))
                }
            }
        }
        AlbumTimePill(
            time = album.time,
            status = album.delivery?.status,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
        )
    }
}

/** "3 photos from Ana, 2.4 MB. 1 downloaded. 14:25" or "You sent 4 photos, 9 MB. 14:10. Delivered". */
@Composable
private fun albumDescription(album: Message.Album): String {
    val count = album.tiles.size
    val photos = pluralStringResource(Res.plurals.group_album_photos, count, count)
    val size = groupBytesText(album.totalBytes)
    val sender = album.sender
    return if (sender == null) {
        val waiting = album.tiles.count { it.state is Tile.State.Queued }
        buildList {
            add(stringResource(Res.string.group_album_own_description, photos, size))
            add(album.time)
            album.delivery?.let { add(deliveryDescription(it)) }
            if (waiting > 0) add(pluralStringResource(Res.plurals.group_album_waiting, waiting, waiting))
        }.joinToString(". ")
    } else {
        val ready = album.tiles.count { it.state is Tile.State.Done }
        listOf(
            stringResource(Res.string.group_album_description, photos, sender.nickname, size),
            pluralStringResource(Res.plurals.group_album_downloaded, ready, ready),
            album.time,
        ).joinToString(". ")
    }
}

/** The screen reader action for one tile, or null when the tile has nothing to do. */
@Composable
private fun tileAction(
    tile: Tile,
    onOpen: (Int) -> Unit,
    onDownload: (Int) -> Unit,
    onCancel: (Int) -> Unit,
    onRetry: (Int) -> Unit,
): CustomAccessibilityAction? {
    val number = tile.index + 1
    val state = tile.state
    return when {
        state is Tile.State.Done || state is Tile.State.Queued ->
            CustomAccessibilityAction(stringResource(Res.string.group_photo_open, number)) { onOpen(tile.index); true }
        state is Tile.State.Preview ->
            CustomAccessibilityAction(stringResource(Res.string.group_photo_download, number, groupBytesText(state.bytes))) {
                onDownload(tile.index)
                true
            }
        state is Tile.State.Loading ->
            CustomAccessibilityAction(stringResource(Res.string.group_photo_cancel_numbered, number)) { onCancel(tile.index); true }
        state is Tile.State.Failed ->
            CustomAccessibilityAction(stringResource(Res.string.group_photo_retry_numbered, number)) { onRetry(tile.index); true }
        else -> null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumTile(
    tile: Tile,
    moreCount: Int,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    val photo = IdentityColors.of(tile.picture.placeholderColor, dark)
    val state = tile.state
    val showsPhoto = moreCount == 0 && (state is Tile.State.Done || state is Tile.State.Queued)
    Box(
        modifier = modifier
            .background(if (showsPhoto) photo.container else colors.surfaceContainerHighest)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
            when {
                moreCount > 0 -> Text(
                    text = stringResource(Res.string.group_album_more, moreCount),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface,
                )
                state is Tile.State.Queued -> Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(Res.drawable.ic_outbox), contentDescription = null, modifier = Modifier.size(AppTokens.Size.iconMedium))
                }
                state is Tile.State.Preview -> {
                    // The offer's preview, blurred: two identity colours stand in for the blurhash.
                    Row(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.2f
                                scaleY = 1.2f
                            }
                            .blur(10.dp),
                    ) {
                        Box(Modifier.weight(1f).fillMaxSize().background(photo.container))
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(IdentityColors.of(tile.picture.placeholderColor + 3, dark).container),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(Res.drawable.ic_download), contentDescription = null, modifier = Modifier.size(AppTokens.Size.iconMedium))
                        Text(groupBytesText(state.bytes), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
                state is Tile.State.Loading -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        val fraction = if (state.totalBytes > 0) state.doneBytes.toFloat() / state.totalBytes else 0f
                        CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(48.dp))
                        IconButton(onClick = onCancel) {
                            Icon(
                                painterResource(Res.drawable.ic_close),
                                contentDescription = stringResource(Res.string.group_photo_cancel),
                                modifier = Modifier.size(AppTokens.Size.iconMedium),
                            )
                        }
                    }
                    Text(
                        groupBytesOfText(state.doneBytes, state.totalBytes),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
                state is Tile.State.Failed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(painterResource(Res.drawable.ic_error), contentDescription = null, tint = colors.error, modifier = Modifier.size(AppTokens.Size.icon))
                    TextButton(onClick = onRetry) { Text(stringResource(Res.string.group_photo_retry)) }
                }
                else -> Unit
            }
        }
    }
}

/** The inverse-surface time pill with the own album's delivery icon (cross-fades; instant under reduce motion). */
@Composable
private fun AlbumTimePill(time: String, status: Delivery.Status?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val motion = rememberAppMotion()
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.inverseSurface)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(time, style = MaterialTheme.typography.labelSmall, color = colors.inverseOnSurface, maxLines = 1)
        if (status != null) {
            Crossfade(targetState = status, animationSpec = motion.stateChange(), label = "albumStatus") { shown ->
                Icon(
                    painter = painterResource(deliveryIcon(shown)),
                    contentDescription = null,
                    tint = colors.inverseOnSurface,
                    modifier = Modifier.size(AppTokens.Size.iconMedium),
                )
            }
        }
    }
}
