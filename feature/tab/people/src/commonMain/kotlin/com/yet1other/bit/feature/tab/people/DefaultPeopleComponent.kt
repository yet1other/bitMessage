package com.yet1other.bit.feature.tab.people

import com.arkivanov.decompose.ComponentContext
import dev.zacsweers.metro.Inject

internal class DefaultPeopleComponent(
    componentContext: ComponentContext,
) : PeopleComponent, ComponentContext by componentContext {

}

@Inject
internal class DefaultPeopleComponentFactory(
) : PeopleComponent.Factory {
    override fun invoke(componentContext: ComponentContext): PeopleComponent =
        DefaultPeopleComponent(componentContext)
}
