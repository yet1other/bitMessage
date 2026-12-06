package com.yet1other.bit.feature.groupchat.dialog.leave

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/**
 * "Leave Camp B?" confirmation (Groupmgmt-states): icon logout, body "You stop getting messages from this group.
 * Your messages stay on the members' phones. To come back, a member has to add you again.", Cancel / Leave.
 *
 * No Default yet: **M6** (leaving makes the creator rotate the epoch, ADR-012; the chat leaves the lists). No store.
 */
interface LeaveGroupComponent {
    val model: Value<Model>

    fun onLeaveClicked()

    fun onCancelClicked()

    data class Model(val groupName: String)

    sealed interface Output {
        data object Confirmed : Output

        data object Cancelled : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            groupName: String,
            onOutput: (Output) -> Unit,
        ): LeaveGroupComponent
    }
}
