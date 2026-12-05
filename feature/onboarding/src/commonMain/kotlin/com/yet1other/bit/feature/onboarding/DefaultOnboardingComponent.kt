package com.yet1other.bit.feature.onboarding

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.feature.onboarding.mapper.toModel
import com.yet1other.bit.feature.onboarding.store.OnboardingStore
import com.yet1other.bit.feature.onboarding.store.OnboardingStoreFactory
import dev.zacsweers.metro.Inject

internal class DefaultOnboardingComponent(
    componentContext: ComponentContext,
    storeFactory: OnboardingStoreFactory,
) : OnboardingComponent, ComponentContext by componentContext {

    private val store = instanceKeeper.getStore { storeFactory.create() }

    override val model: Value<OnboardingComponent.Model> = store.asValue().map { it.toModel() }

    override fun onPrimaryClicked() = store.accept(OnboardingStore.Intent.Primary)

    override fun onSecondaryClicked() = store.accept(OnboardingStore.Intent.Secondary)

    override fun onBackClicked() = store.accept(OnboardingStore.Intent.Back)

    override fun onNicknameChanged(text: String) = store.accept(OnboardingStore.Intent.ChangeNickname(text))

    /** No profile photos yet, so the Model never offers the button. */
    override fun onAddPhotoClicked() = Unit
}

@Inject
internal class DefaultOnboardingComponentFactory(
    private val storeFactory: OnboardingStoreFactory,
) : OnboardingComponent.Factory {
    override fun invoke(componentContext: ComponentContext): OnboardingComponent =
        DefaultOnboardingComponent(componentContext, storeFactory)
}
