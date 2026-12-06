package com.yet1other.bit.feature.tab.people.page.newgroup

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.people.PreviewPeopleComponent

/**
 * For Compose previews and UI tests: "Camp B" with Ana and Nino invited; [error] shows the empty name with its
 * error. Interactive: typing, toggling and Create update the Model.
 */
class PreviewNewGroupComponent(error: Boolean = false) : NewGroupComponent {

    private val mutableModel = MutableValue(
        buildModel(
            name = if (error) "" else "Camp B",
            nameError = error,
            selected = setOf(PreviewPeopleComponent.ana.chat, PreviewPeopleComponent.nino.chat),
        ),
    )
    override val model: Value<NewGroupComponent.Model> = mutableModel

    override fun onNameChanged(text: String) {
        val current = mutableModel.value
        mutableModel.value =
            buildModel(text, nameError = current.nameError && text.isBlank(), selected = current.selected())
    }

    override fun onPersonToggled(chat: ChatId) {
        val current = mutableModel.value
        val selected = current.selected()
        val next = when {
            chat in selected -> selected - chat
            selected.size < MAX_MEMBERS -> selected + chat
            else -> selected
        }
        mutableModel.value = buildModel(current.name, current.nameError, next)
    }

    override fun onCreateClicked() {
        val current = mutableModel.value
        if (current.name.isBlank()) mutableModel.value = buildModel(current.name, nameError = true, current.selected())
    }

    override fun onCloseClicked() = Unit

    private fun NewGroupComponent.Model.selected(): Set<ChatId> =
        people.filter { it.selected }.map { it.person.chat }.toSet()

    private fun buildModel(name: String, nameError: Boolean, selected: Set<ChatId>) = NewGroupComponent.Model(
        name = name,
        nameError = nameError,
        people = PreviewPeopleComponent.inArea.map { NewGroupComponent.Candidate(it, it.chat in selected) },
        selectedCount = selected.size,
        maxMembers = MAX_MEMBERS,
        canCreate = !nameError,
    )

    private companion object {
        const val MAX_MEMBERS = 15
    }
}
