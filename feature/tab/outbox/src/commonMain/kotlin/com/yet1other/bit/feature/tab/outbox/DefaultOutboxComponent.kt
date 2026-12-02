package com.yet1other.bit.feature.tab.outbox

import com.arkivanov.decompose.ComponentContext
import dev.zacsweers.metro.Inject

internal class DefaultOutboxComponent(
    componentContext: ComponentContext,
) : OutboxComponent, ComponentContext by componentContext

@Inject
internal class DefaultOutboxComponentFactory : OutboxComponent.Factory {
    override fun invoke(componentContext: ComponentContext): OutboxComponent = DefaultOutboxComponent(componentContext)
}
