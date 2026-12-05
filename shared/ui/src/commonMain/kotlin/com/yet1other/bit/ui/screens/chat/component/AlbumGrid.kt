package com.yet1other.bit.ui.screens.chat.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yet1other.bit.feature.chat.ChatComponent.Body
import com.yet1other.bit.feature.chat.ChatComponent.Tile
import com.yet1other.bit.feature.chat.ChatComponent.TileState
import com.yet1other.bit.feature.chat.MessageStatus
import com.yet1other.bit.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val Gap = 2.dp
private val Half = (BubbleDefaults.MediaWidth - Gap) / 2
private val ThirdRow = 100.dp

/**
 * Photos in a grid (Album.dc.html): 264 dp wide in the bubble shape, 2 dp gaps. 1 photo at its ratio (height
 * 120-320 dp), 2 side by side, 3 as one tall tile and two stacked, 4 and more as 2 x 2 with "+N" on the last
 * tile. Tiles paint their identity placeholder colour until photos arrive (M7). The time and status sit on an
 * inverse-surface pill at the bottom end. Hidden from screen readers: the album is one element the caller
 * labels ("6 photos from Sam, 24 MB. 2 downloaded.").
 */
@Composable
internal fun AlbumGrid(
    album: Body.Album,
    mine: Boolean,
    time: String,
    status: MessageStatus?,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val tiles = album.tiles
    Box(
        modifier = modifier
            .width(BubbleDefaults.MediaWidth)
            .clip(shape)
            .clearAndSetSemantics { },
    ) {
        when {
            tiles.isEmpty() -> Unit
            tiles.size == 1 -> {
                val ratio = album.ratio?.takeIf { it > 0f } ?: 1f
                val height = (BubbleDefaults.MediaWidth / ratio).coerceIn(120.dp, 320.dp)
                AlbumTile(tiles[0], BubbleDefaults.MediaWidth, height)
            }
            tiles.size == 2 -> Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                AlbumTile(tiles[0], Half, Half)
                AlbumTile(tiles[1], Half, Half)
            }
            tiles.size == 3 -> Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                AlbumTile(tiles[0], Half, ThirdRow * 2 + Gap)
                Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                    AlbumTile(tiles[1], Half, ThirdRow)
                    AlbumTile(tiles[2], Half, ThirdRow)
                }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                val hidden = (album.count - 3).takeIf { album.count > 4 }
                Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    AlbumTile(tiles[0], Half, Half)
                    AlbumTile(tiles[1], Half, Half)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    AlbumTile(tiles[2], Half, Half)
                    AlbumTile(tiles[3], Half, Half, more = hidden)
                }
            }
        }
        TimePill(time, status, Modifier.align(Alignment.BottomEnd).padding(6.dp))
    }
}

/** One tile: placeholder colour, plus what its state shows (download chip, progress, error, Outbox badge). */
@Composable
private fun AlbumTile(tile: Tile, width: Dp, height: Dp, more: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val placeholder = IdentityColors.of(tile.placeholder, LocalDarkTheme.current)
    Box(
        modifier = Modifier
            .size(width, height)
            .background(placeholder.container),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides placeholder.onContainer) {
            when (tile.state) {
                TileState.Preview -> SizeChip(Res.drawable.ic_download, tile.bytes)
                TileState.Loading -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val progress = tile.progress
                    if (progress != null) {
                        CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(AppTokens.Size.iconLarge))
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(AppTokens.Size.iconLarge))
                    }
                    val done = tile.doneBytes
                    val total = tile.bytes
                    if (done != null && total != null) {
                        SizeLabel(bytesOfText(done, total))
                    }
                }
                TileState.Failed -> Surface(shape = CircleShape, color = colors.errorContainer, contentColor = colors.onErrorContainer) {
                    Icon(
                        painterResource(Res.drawable.ic_error),
                        contentDescription = null,
                        modifier = Modifier.padding(8.dp).size(AppTokens.Size.icon),
                    )
                }
                TileState.Done -> Unit
                TileState.Queued -> QueuedBadge(Modifier.align(Alignment.TopEnd).padding(6.dp))
            }
            if (more != null) {
                Box(
                    modifier = Modifier
                        .size(width, height)
                        .background(colors.scrim.copy(alpha = AppTokens.Opacity.scrim)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(Res.string.chat_album_more, more),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.inverseOnSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun SizeChip(icon: DrawableResource, bytes: Long?) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(AppTokens.Size.iconMedium))
            if (bytes != null) Text(bytesText(bytes), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SizeLabel(text: String) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
private fun BoxScope.QueuedBadge(modifier: Modifier) {
    Surface(
        modifier = modifier.size(28.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(Res.drawable.ic_outbox), contentDescription = null, modifier = Modifier.size(AppTokens.Size.iconSmall))
        }
    }
}

/** Time and status on an inverse-surface pill over a photo. */
@Composable
internal fun TimePill(time: String, status: MessageStatus?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        BubbleTimeRow(
            time = time,
            status = status,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            iconSize = AppTokens.Size.iconSmall,
            readTint = MaterialTheme.colorScheme.inversePrimary,
        )
    }
}
