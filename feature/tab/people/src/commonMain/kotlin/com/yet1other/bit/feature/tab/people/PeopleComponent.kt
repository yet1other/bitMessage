package com.yet1other.bit.feature.tab.people

import com.arkivanov.decompose.ComponentContext

interface PeopleComponent {

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext): PeopleComponent
    }
}
