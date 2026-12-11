package com.yet1other.bit.ui.screens.tab.main.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.tab.main.search.PreviewSearchComponent
import com.yet1other.bit.feature.tab.main.search.SearchComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_arrow_back
import com.yet1other.bit.resources.ic_close
import com.yet1other.bit.resources.ic_history
import com.yet1other.bit.resources.ic_reach_nearby
import com.yet1other.bit.resources.ic_search
import com.yet1other.bit.resources.people_search
import com.yet1other.bit.resources.search_close
import com.yet1other.bit.resources.search_field_all
import com.yet1other.bit.resources.search_nearby_now
import com.yet1other.bit.resources.search_nearby_person
import com.yet1other.bit.resources.search_no_results
import com.yet1other.bit.resources.search_no_results_hint
import com.yet1other.bit.resources.search_recent
import com.yet1other.bit.resources.search_recent_clear_all
import com.yet1other.bit.resources.search_recent_remove
import com.yet1other.bit.resources.search_results_count
import com.yet1other.bit.resources.tab_chats
import com.yet1other.bit.ui.common.AppSearchBar
import com.yet1other.bit.ui.common.AvatarBadge
import com.yet1other.bit.ui.common.AvatarSize
import com.yet1other.bit.ui.common.EmptyState
import com.yet1other.bit.ui.common.IdentityAvatar
import com.yet1other.bit.ui.common.SectionHeader
import com.yet1other.bit.ui.common.rememberAppMotion
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Opens search from the round button on Chats or People. The tabs provide it; null in previews (no button). */
internal val LocalOpenSearch = staticCompositionLocalOf<((SearchComponent.Origin) -> Unit)?> { null }

/**
 * N3: the search page over the tabs. It grows out of the round button at the top right (scale from the top-end
 * corner, about 500 ms on default spatial) and shrinks back into it; with Reduce motion it cross-fades in 150 ms.
 * The last open search stays drawn while it shrinks away.
 */
@Composable
internal fun SearchOverlay(slot: Value<ChildSlot<*, SearchComponent>>, modifier: Modifier = Modifier) {
    val child by slot.subscribeAsState()
    val open = child.child?.instance
    var shown by remember { mutableStateOf(open) }
    if (open != null) shown = open
    val motion = rememberAppMotion()
    val origin = TransformOrigin(1f, 0f)
    val enter: EnterTransition = if (motion.reduceMotion) {
        motion.fadeEnter()
    } else {
        fadeIn(motion.fastEffects()) + scaleIn(motion.defaultSpatial(), initialScale = ClosedScale, transformOrigin = origin)
    }
    val exit: ExitTransition = if (motion.reduceMotion) {
        motion.fadeExit()
    } else {
        fadeOut(motion.fastEffects()) + scaleOut(motion.defaultSpatial(), targetScale = ClosedScale, transformOrigin = origin)
    }
    AnimatedVisibility(visible = open != null, modifier = modifier, enter = enter, exit = exit) {
        shown?.let { SearchContent(it) }
    }
}

/** How small the page is when it starts growing out of the button, or ends shrinking into it. */
private const val ClosedScale = 0.85f

@Composable
internal fun SearchContent(component: SearchComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    val backProgress by component.backProgress.subscribeAsState()
    val motion = rememberAppMotion()
    val colors = MaterialTheme.colorScheme
    val placeholder = stringResource(
        if (model.origin == SearchComponent.Origin.People) Res.string.people_search else Res.string.search_field_all,
    )
    val focus = remember { FocusRequester() }
    // The keyboard is asked for when the transform starts, not after it.
    LaunchedEffect(Unit) { focus.requestFocus() }

    Surface(
        color = colors.surface,
        modifier = modifier
            .fillMaxSize()
            // Predictive back: page scale 1 to 0.9 and corners 0 to 28 dp with the gesture (no scale with Reduce motion).
            .graphicsLayer {
                val scale = if (motion.reduceMotion) 1f else 1f - BackShrink * backProgress
                scaleX = scale
                scaleY = scale
                shape = RoundedCornerShape((BackCornerDp * backProgress).dp)
                clip = backProgress > 0f
            }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape && event.type == KeyEventType.KeyUp) {
                    component.onCloseClicked()
                    true
                } else {
                    false
                }
            }
            .semantics { paneTitle = placeholder },
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = TopRowHeight).padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = component::onCloseClicked) {
                    Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.search_close))
                }
                AppSearchBar(
                    query = model.query,
                    onQueryChange = component::onQueryChanged,
                    placeholder = placeholder,
                    onSearch = { component.onSearchSubmitted() },
                    textFieldModifier = Modifier.focusRequester(focus),
                    minHeight = FieldHeight,
                    modifier = Modifier.weight(1f),
                )
            }
            val results = model.results
            when {
                model.query.isBlank() -> StartPage(model, component)
                results == null -> Spacer(Modifier.fillMaxSize())
                results.chats.isEmpty() -> NoResults(results.query)
                else -> ResultList(results, component)
            }
            ResultCount(model)
        }
    }
}

private const val BackShrink = 0.1f
private const val BackCornerDp = 28f
private val TopRowHeight = 64.dp
private val FieldHeight = 48.dp

/** Nothing typed: Nearby now, then Recent. */
@Composable
private fun StartPage(model: SearchComponent.Model, component: SearchComponent) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = AppTokens.Spacing.space200)) {
        if (model.nearby.isNotEmpty()) {
            item(key = "nearby-header") { SectionHeader(stringResource(Res.string.search_nearby_now)) }
            item(key = "nearby") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(model.nearby, key = { it.id.value }) { person ->
                        NearbyPerson(person, onClick = { component.onChatClicked(person.id) })
                    }
                }
            }
        }
        if (model.recents.isNotEmpty()) {
            item(key = "recent-header") {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader(stringResource(Res.string.search_recent), Modifier.weight(1f))
                    TextButton(onClick = component::onRecentsCleared) {
                        Text(stringResource(Res.string.search_recent_clear_all))
                    }
                }
            }
            items(model.recents, key = { "recent-$it" }) { query ->
                RecentRow(
                    query = query,
                    onClick = { component.onRecentClicked(query) },
                    onRemove = { component.onRecentRemoved(query) },
                )
            }
        }
    }
}

/** 56 dp avatar with the reach badge and the name under it; one tap opens the chat. */
@Composable
private fun NearbyPerson(person: SearchComponent.Person, onClick: () -> Unit) {
    val label = stringResource(Res.string.search_nearby_person, person.name)
    Column(
        modifier = Modifier
            .width(NearbyWidth)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IdentityAvatar(
            initial = person.initials,
            colorIndex = person.colorIndex,
            size = AvatarSize.Large,
            badge = { AvatarBadge(painterResource(Res.drawable.ic_reach_nearby)) },
        )
        Text(
            text = person.name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private val NearbyWidth = 80.dp

@Composable
private fun RecentRow(query: String, onClick: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTokens.Size.touchTarget + 8.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_history),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(AppTokens.Size.icon),
        )
        Text(
            text = query,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove) {
            Icon(
                painter = painterResource(Res.drawable.ic_close),
                contentDescription = stringResource(Res.string.search_recent_remove, query),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

/** Phase 1: only Chats (people and message text have no search in the data layer yet, so no filter chips). */
@Composable
private fun ResultList(results: SearchComponent.Results, component: SearchComponent) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = AppTokens.Spacing.space200)) {
        item(key = "chats-header") { SectionHeader(stringResource(Res.string.tab_chats)) }
        items(results.chats, key = { it.id.value }) { hit ->
            ChatHitRow(hit, onClick = { component.onChatClicked(hit.id) })
        }
    }
}

/** Avatar, the name with the match marked, the last message under it. Read as the name, then the line. */
@Composable
private fun ChatHitRow(hit: SearchComponent.ChatHit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val mark = SpanStyle(background = colors.tertiaryContainer, color = colors.onTertiaryContainer)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IdentityAvatar(
            initial = hit.initials,
            colorIndex = hit.colorIndex,
            size = AvatarSize.Medium,
            badge = if (hit.nearby) {
                { AvatarBadge(painterResource(Res.drawable.ic_reach_nearby), size = 18.dp) }
            } else {
                null
            },
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = hit.name.marked(hit.nameMatch, mark),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            hit.line?.let { line ->
                Text(
                    text = line.marked(hit.lineMatch, mark),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val RowHeight = 72.dp

private fun String.marked(range: IntRange?, style: SpanStyle): AnnotatedString = buildAnnotatedString {
    if (range == null || range.first < 0 || range.last >= length) {
        append(this@marked)
        return@buildAnnotatedString
    }
    append(substring(0, range.first))
    withStyle(style) { append(substring(range)) }
    append(substring(range.last + 1))
}

/** Says what was searched and where search looks, so nobody takes it for a fault or a lost message. */
@Composable
private fun NoResults(query: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        EmptyState(
            title = stringResource(Res.string.search_no_results, query),
            icon = painterResource(Res.drawable.ic_search),
            body = stringResource(Res.string.search_no_results_hint),
            iconShape = null,
            modifier = Modifier.padding(top = 48.dp),
        )
    }
}

/** Announced politely once typing stops: "5 results", or the no-results line. Not drawn. */
@Composable
private fun ResultCount(model: SearchComponent.Model) {
    val results = model.results ?: return
    val text = if (results.chats.isEmpty()) {
        stringResource(Res.string.search_no_results, results.query)
    } else {
        pluralStringResource(Res.plurals.search_results_count, results.chats.size, results.chats.size)
    }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = text
        },
    )
}

@Preview
@Composable
private fun SearchStartPreview() {
    AppTheme { SearchContent(PreviewSearchComponent()) }
}

@Preview
@Composable
private fun SearchResultsPreview() {
    AppTheme(darkTheme = true) { SearchContent(PreviewSearchComponent(PreviewSearchComponent.results())) }
}

@Preview
@Composable
private fun SearchNoResultsPreview() {
    AppTheme { SearchContent(PreviewSearchComponent(PreviewSearchComponent.none())) }
}
