package com.yet1other.bit.feature.tab.outbox

import com.arkivanov.decompose.ComponentContext

/** C9 Outbox: messages waiting for a peer in range. Its content comes with M4; the tab is there now. */
interface OutboxComponent {

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext): OutboxComponent
    }
}
