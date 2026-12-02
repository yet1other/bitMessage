package com.yet1other.bit.feature.tab.settings.di

import com.yet1other.bit.feature.tab.settings.about.AboutComponent
import com.yet1other.bit.feature.tab.settings.about.DefaultAboutComponentFactory
import com.yet1other.bit.feature.tab.settings.dialog.DefaultEditNicknameComponentFactory
import com.yet1other.bit.feature.tab.settings.dialog.EditNicknameComponent
import com.yet1other.bit.feature.tab.settings.list.DefaultSettingsComponentFactory
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Binds
import dev.zacsweers.metro.ContributesTo

@ContributesTo(AppScope::class)
@BindingContainer
abstract class SettingsBindings {
    @Binds
    internal abstract val DefaultSettingsComponentFactory.bindSettingsComponentFactory: SettingsComponent.Factory

    @Binds
    internal abstract val DefaultAboutComponentFactory.bindAboutComponentFactory: AboutComponent.Factory

    @Binds
    internal abstract val DefaultEditNicknameComponentFactory.bindEditNicknameComponentFactory: EditNicknameComponent.Factory
}
