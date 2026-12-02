package com.yet1other.bit.ui.screens.tab.chats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.extensions.compose.experimental.panels.ChildPanels
import com.arkivanov.decompose.extensions.compose.experimental.panels.HorizontalChildPanelsLayout
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.PredictiveBackParams
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.materialPredictiveBackAnimatable
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.chats_no_selection
import com.yet1other.bit.ui.screens.chat.ChatContent
import com.yet1other.bit.ui.screens.tab.main.PanelPlaceholder
import org.jetbrains.compose.resources.stringResource

/** The Chats tab: the list and the open chat, one over the other or side by side (the component's mode). */
@Composable
fun ChatsPanelContent(
    component: ChatsPanelComponent,
    modifier: Modifier = Modifier,
) {
    val panels by component.panels.subscribeAsState()
    val twoPanes = panels.mode != ChildPanelsMode.SINGLE

    ChildPanels(
        panels = component.panels,
        mainChild = {
            ChatsContent(
                component = it.instance,
                selected = if (twoPanes) panels.details?.instance?.id else null,
            )
        },
        detailsChild = { ChatContent(it.instance.component, showBack = !twoPanes) },
        modifier = modifier,
        secondPanelPlaceholder = { PanelPlaceholder(stringResource(Res.string.chats_no_selection)) },
        layout = remember { HorizontalChildPanelsLayout(dualWeights = 0.4f to 0.6f) },
        predictiveBackParams = { state ->
            if (state.mode == ChildPanelsMode.SINGLE && state.details != null) {
                PredictiveBackParams(
                    backHandler = component.backHandler,
                    onBack = component::onBackClicked,
                    animatable = ::materialPredictiveBackAnimatable,
                )
            } else {
                null
            }
        },
    )
}
