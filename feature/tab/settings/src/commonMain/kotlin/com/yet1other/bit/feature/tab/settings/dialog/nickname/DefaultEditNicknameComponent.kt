package com.yet1other.bit.feature.tab.settings.dialog.nickname

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.extensions.coroutines.labels
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.common.decompose.coroutineScope
import com.yet1other.bit.feature.tab.settings.dialog.nickname.mapper.toModel
import com.yet1other.bit.feature.tab.settings.dialog.nickname.store.EditNicknameStore
import com.yet1other.bit.feature.tab.settings.dialog.nickname.store.EditNicknameStoreFactory
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

internal class DefaultEditNicknameComponent(
    componentContext: ComponentContext,
    storeFactory: EditNicknameStoreFactory,
    nickname: String,
    private val onFinished: () -> Unit,
) : EditNicknameComponent, ComponentContext by componentContext {

    private val store = instanceKeeper.getStore { storeFactory.create(nickname) }

    override val model: Value<EditNicknameComponent.Model> = store.asValue().map { it.toModel() }

    init {
        coroutineScope().launch {
            store.labels.collect { label ->
                when (label) {
                    EditNicknameStore.Label.Saved -> onFinished()
                }
            }
        }
    }

    override fun onTextChanged(text: String) = store.accept(EditNicknameStore.Intent.ChangeText(text))

    override fun onSaveClicked() = store.accept(EditNicknameStore.Intent.Save)

    override fun onCancelClicked() = onFinished()
}

@Inject
internal class DefaultEditNicknameComponentFactory(
    private val storeFactory: EditNicknameStoreFactory,
) : EditNicknameComponent.Factory {
    override fun invoke(
        componentContext: ComponentContext,
        nickname: String,
        onFinished: () -> Unit,
    ): EditNicknameComponent = DefaultEditNicknameComponent(componentContext, storeFactory, nickname, onFinished)
}
