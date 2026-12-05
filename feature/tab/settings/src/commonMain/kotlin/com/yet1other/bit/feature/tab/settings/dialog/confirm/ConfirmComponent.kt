package com.yet1other.bit.feature.tab.settings.dialog.confirm

/**
 * A confirmation dialog: an icon, a title, a body, Cancel and the confirm button ("Turn off", "Unpair"). The
 * parent's Dialog type carries what the text needs (which peer to unpair).
 */
interface ConfirmComponent {
    fun onConfirmClicked()

    fun onCancelClicked()

    sealed interface Output {
        data object Confirmed : Output
        data object Cancelled : Output
    }
}
