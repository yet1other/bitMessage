package com.yet1other.bit.feature.tab.main.search

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.main.search.mapper.toModel
import com.yet1other.bit.feature.tab.main.search.store.SearchStore
import com.yet1other.bit.feature.tab.main.search.store.SearchStoreFactory
import dev.zacsweers.metro.Inject

internal class DefaultSearchComponent(
    componentContext: ComponentContext,
    storeFactory: SearchStoreFactory,
    origin: SearchComponent.Origin,
    recents: RecentSearches,
    private val onOutput: (SearchComponent.Output) -> Unit,
) : SearchComponent, ComponentContext by componentContext {

    private val store = instanceKeeper.getStore { storeFactory.create(recents) }

    override val model: Value<SearchComponent.Model> = store.asValue().map { it.toModel(origin) }

    override val backProgress = MutableValue(0f)

    /** System back and the back gesture: the progress drives the shrink, letting go closes, cancel springs back. */
    private val back = BackCallback(
        onBackStarted = { backProgress.value = it.progress },
        onBackProgressed = { backProgress.value = it.progress },
        onBackCancelled = { backProgress.value = 0f },
        onBack = ::onCloseClicked,
    )

    init {
        backHandler.register(back)
    }

    override fun onQueryChanged(query: String) = store.accept(SearchStore.Intent.ChangeQuery(query))

    override fun onSearchSubmitted() = store.accept(SearchStore.Intent.SaveQuery)

    override fun onRecentClicked(query: String) = store.accept(SearchStore.Intent.ChangeQuery(query))

    override fun onRecentRemoved(query: String) = store.accept(SearchStore.Intent.RemoveRecent(query))

    override fun onRecentsCleared() = store.accept(SearchStore.Intent.ClearRecents)

    override fun onChatClicked(id: ChatId) {
        store.accept(SearchStore.Intent.SaveQuery)
        onOutput(SearchComponent.Output.OpenChat(id))
    }

    override fun onCloseClicked() = onOutput(SearchComponent.Output.Close)
}

@Inject
internal class DefaultSearchComponentFactory(
    private val storeFactory: SearchStoreFactory,
) : SearchComponent.Factory {
    override fun invoke(
        componentContext: ComponentContext,
        origin: SearchComponent.Origin,
        recents: RecentSearches,
        onOutput: (SearchComponent.Output) -> Unit,
    ): SearchComponent = DefaultSearchComponent(componentContext, storeFactory, origin, recents, onOutput)
}
