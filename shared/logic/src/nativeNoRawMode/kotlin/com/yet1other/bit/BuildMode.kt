package com.yet1other.bit

import com.yet1other.bit.di.AppGraph
import com.yet1other.bit.messaging.session.SessionLayerFactory

/** Every build without raw mode (Release, CI): no session layer until Noise (M2), no debug links. */
internal object BuildMode {
    val sessions: SessionLayerFactory = SessionLayerFactory.Unavailable

    fun debugLinks(graph: AppGraph): ((String) -> Unit) = {}
}
