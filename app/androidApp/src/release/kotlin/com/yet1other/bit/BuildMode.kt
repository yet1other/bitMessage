package com.yet1other.bit

import com.yet1other.bit.di.AppGraph
import com.yet1other.bit.messaging.session.SessionLayerFactory

/** Release build: no raw mode (checked by :androidApp:checkReleaseHasNoRawMode), no Noise before M2. */
internal object BuildMode {
    val sessions: SessionLayerFactory = SessionLayerFactory.Unavailable

    fun debugLinks(graph: AppGraph): (String) -> Unit = {}
}
