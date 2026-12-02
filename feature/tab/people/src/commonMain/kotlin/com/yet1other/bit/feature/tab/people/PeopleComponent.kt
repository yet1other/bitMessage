package com.yet1other.bit.feature.tab.people

import com.arkivanov.decompose.ComponentContext

/** C6 People: the peers met nearby. Its content comes with M3; the tab is there now. */
interface PeopleComponent {

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext): PeopleComponent
    }
}
