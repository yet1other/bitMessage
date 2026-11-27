package com.yet1other.bit.feature.home

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.DeliveryStatus

/** For Compose previews and UI tests. */
class PreviewHomeComponent(
    rows: List<HomeComponent.Row> = listOf(
        HomeComponent.Row(ChatId(1), "3F2A", nearby = true, preview = "On my way", previewMine = true,
            status = DeliveryStatus.Delivered, time = "14:04"),
        HomeComponent.Row(ChatId(2), "91C0", nearby = false, preview = "See you at the gate", previewMine = false,
            status = null, time = "12:30"),
    ),
) : HomeComponent {
    override val model: Value<HomeComponent.Model> = MutableValue(HomeComponent.Model(rows))
    override fun onChatClicked(id: ChatId) = Unit
}
