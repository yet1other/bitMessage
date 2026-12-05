package com.yet1other.bit.feature.tab.people.page.newgroup

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.people.PeopleComponent

/**
 * C8 New group, a full-screen page from the Home FAB or New chat: Close, the title, Create, the Group name field
 * ("Members see this name", "Enter a group name" on error), the lock note ("Only people you invite can join … Up to
 * 16 members.") and "Invite people in this area · 2 of 15 selected" with a checkbox per person.
 *
 * Beyond the code: groups come with M6 (group keys, membership). There is no Default; ChatsPanel hosts this page
 * once it has one. [PreviewNewGroupComponent] draws the design.
 */
interface NewGroupComponent {
    val model: Value<Model>

    fun onNameChanged(text: String)

    fun onPersonToggled(chat: ChatId)

    /** Shows [Model.nameError] when the name is blank; otherwise creates the group. */
    fun onCreateClicked()

    fun onCloseClicked()

    data class Model(
        val name: String,
        /** "Enter a group name". */
        val nameError: Boolean,
        val people: List<Candidate>,
        val selectedCount: Int,
        /** 15 others; the group holds 16 with you. */
        val maxMembers: Int,
        /** False while [nameError] shows (the design greys Create). */
        val canCreate: Boolean,
    )

    /** A person in the area and whether they are invited; unselected rows lock once [Model.maxMembers] is reached. */
    data class Candidate(
        val person: PeopleComponent.Person,
        val selected: Boolean,
    )

    sealed interface Output {
        data object Close : Output
        data class Created(val chat: ChatId) : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): NewGroupComponent
    }
}
