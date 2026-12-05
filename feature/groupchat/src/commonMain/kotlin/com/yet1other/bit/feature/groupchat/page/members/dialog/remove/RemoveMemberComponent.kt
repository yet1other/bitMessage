package com.yet1other.bit.feature.groupchat.page.members.dialog.remove

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.MemberKey

/**
 * "Remove Giorgi from Camp B?" (Groupmgmt-states, "Remove: the key changes"): icon person_remove, body "Giorgi
 * stops getting new messages. The group key changes, and members get the new key when they meet. Messages Giorgi
 * already has stay on their phone.", Cancel / Remove.
 *
 * No Default yet: **M6** (`GroupKeyManager.rotate` with the removed member, GROUP_KEY_UPDATE through the Outbox,
 * ADR-012). No store.
 */
interface RemoveMemberComponent {
    val model: Value<Model>

    fun onRemoveClicked()

    fun onCancelClicked()

    data class Model(
        val memberName: String,
        val groupName: String,
    )

    sealed interface Output {
        data class Confirmed(val member: MemberKey) : Output

        data object Cancelled : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            member: MemberKey,
            onOutput: (Output) -> Unit,
        ): RemoveMemberComponent
    }
}
