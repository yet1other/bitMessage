package com.yet1other.bit.feature.tab.settings.store

import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.domain.identity.IdentityKeysView
import com.yet1other.bit.domain.identity.IdentityRepository
import com.yet1other.bit.domain.identity.IdentityState
import com.yet1other.bit.domain.identity.MyIdentity
import com.yet1other.bit.domain.settings.AboutInfo
import com.yet1other.bit.domain.settings.SettingsRepository
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.SettingsComponent.Dialog
import com.yet1other.bit.feature.tab.settings.mapper.toModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStoreTest {

    private val identityState = MutableStateFlow<IdentityState>(
        IdentityState.Ready(MyIdentity("Ruslan", IdentityKeysView("3F2A 9C1E 77B0 D45A", 4, "qr"))),
    )
    private val theme = MutableStateFlow(ThemeMode.System)
    private val renamed = mutableListOf<String>()

    private val identity = object : IdentityRepository {
        override val state = identityState
        override suspend fun prepare(): IdentityKeysView? = null
        override suspend fun finish(nickname: String) = true
        override suspend fun rename(nickname: String) = renamed.add(nickname)
    }

    private val settings = object : SettingsRepository {
        override val theme = this@SettingsStoreTest.theme
        override suspend fun setTheme(mode: ThemeMode) {
            theme.value = mode
        }
        override val about = AboutInfo("1.0", 1)
    }

    private fun store() = SettingsStoreFactory(DefaultStoreFactory(), identity, settings).create()

    @BeforeTest
    fun setUp() {
        isAssertOnMainThreadEnabled = false
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        isAssertOnMainThreadEnabled = true
    }

    @Test
    fun showsTheIdentityAndEditsTheNickname() {
        val store = store()
        val model = store.state.toModel(settings.about)
        assertEquals("Ruslan", model.nickname)
        assertEquals("R", model.initial)
        assertEquals(4, model.colorIndex)

        store.accept(SettingsStore.Intent.Edit)
        store.accept(SettingsStore.Intent.ChangeNickname("   "))
        store.accept(SettingsStore.Intent.SaveNickname)
        assertEquals(Dialog.EditNickname("   ", error = true), store.state.dialog)
        assertEquals(emptyList(), renamed)

        store.accept(SettingsStore.Intent.ChangeNickname("Sam"))
        store.accept(SettingsStore.Intent.SaveNickname)
        assertEquals(listOf("Sam"), renamed)
        assertNull(store.state.dialog)
    }

    @Test
    fun choosingAThemeStoresItAndClosesTheDialog() {
        val store = store()
        store.accept(SettingsStore.Intent.Show(Dialog.Theme))
        store.accept(SettingsStore.Intent.SelectTheme(ThemeMode.Dark))

        assertEquals(ThemeMode.Dark, theme.value)
        assertEquals(ThemeMode.Dark, store.state.theme)
        assertNull(store.state.dialog)
    }
}
