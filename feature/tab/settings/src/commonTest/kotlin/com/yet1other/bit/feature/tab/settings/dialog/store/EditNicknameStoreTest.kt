package com.yet1other.bit.feature.tab.settings.dialog.store

import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.extensions.coroutines.labels
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.domain.identity.IdentityKeysView
import com.yet1other.bit.domain.identity.IdentityRepository
import com.yet1other.bit.domain.identity.IdentityState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class EditNicknameStoreTest {

    private val renamed = mutableListOf<String>()
    private var renameSucceeds = true

    private val identity = object : IdentityRepository {
        override val state = MutableStateFlow<IdentityState>(IdentityState.Loading)
        override suspend fun prepare(): IdentityKeysView? = null
        override suspend fun finish(nickname: String) = true
        override suspend fun rename(nickname: String): Boolean {
            renamed += nickname
            return renameSucceeds
        }
    }

    private val dispatcher = UnconfinedTestDispatcher()

    private fun store() = EditNicknameStoreFactory(DefaultStoreFactory(), identity).create("Ruslan")

    @BeforeTest
    fun setUp() {
        isAssertOnMainThreadEnabled = false
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        isAssertOnMainThreadEnabled = true
    }

    @Test
    fun startsWithTheCurrentNickname() {
        assertEquals(EditNicknameStore.State("Ruslan"), store().state)
    }

    @Test
    fun aBlankNicknameIsAnErrorUntilTheTextChanges() {
        val store = store()
        store.accept(EditNicknameStore.Intent.ChangeText("   "))
        store.accept(EditNicknameStore.Intent.Save)

        assertEquals(EditNicknameStore.State("   ", error = true), store.state)
        assertEquals(emptyList(), renamed)

        store.accept(EditNicknameStore.Intent.ChangeText("Sam"))
        assertEquals(EditNicknameStore.State("Sam", error = false), store.state)
    }

    @Test
    fun aValidNicknameIsStoredAndSaved() {
        val store = store()
        val labels = mutableListOf<EditNicknameStore.Label>()
        store.labels.onEach { labels += it }.launchIn(TestScope(dispatcher))

        store.accept(EditNicknameStore.Intent.ChangeText("Sam"))
        store.accept(EditNicknameStore.Intent.Save)

        assertEquals(listOf("Sam"), renamed)
        assertEquals(listOf<EditNicknameStore.Label>(EditNicknameStore.Label.Saved), labels)
    }

    @Test
    fun aFailedRenameKeepsTheDialog() {
        renameSucceeds = false
        val store = store()
        val labels = mutableListOf<EditNicknameStore.Label>()
        store.labels.onEach { labels += it }.launchIn(TestScope(dispatcher))

        store.accept(EditNicknameStore.Intent.Save)

        assertEquals(listOf("Ruslan"), renamed)
        assertEquals(emptyList(), labels)
    }
}
