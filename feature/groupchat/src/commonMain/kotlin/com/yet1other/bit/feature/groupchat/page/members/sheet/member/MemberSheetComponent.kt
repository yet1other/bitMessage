package com.yet1other.bit.feature.groupchat.page.members.sheet.member

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.MemberKey
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent

/**
 * The member actions sheet ("Tap a member: actions sheet", Groupmgmt-states): avatar, name, "Via 2 hops · Not
 * verified", then Message privately, View profile, Remove from group. [Model.actions] holds what you can do:
 * Remove only for the creator (ADR-012). The parent handles a pick and closes the sheet.
 *
 * No Default yet: **M6**. No store.
 */
interface MemberSheetComponent {
    val model: Value<Model>

    fun onActionClicked(action: Action)

    /** Drag down, scrim tap or back. */
    fun onDismissed()

    data class Model(
        val member: MemberKey,
        val name: String,
        val initial: String,
        val colorIndex: Int,
        val verified: Boolean,
        val reach: MembersComponent.Reach,
        val actions: List<Action>,
    )

    /** Icons: chat, person, person_remove. */
    enum class Action { MessagePrivately, ViewProfile, Remove }

    sealed interface Output {
        data class Picked(val member: MemberKey, val action: Action) : Output

        data object Dismissed : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            member: MemberKey,
            onOutput: (Output) -> Unit,
        ): MemberSheetComponent
    }
}
