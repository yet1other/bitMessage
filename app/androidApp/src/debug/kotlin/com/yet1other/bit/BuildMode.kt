package com.yet1other.bit

import com.yet1other.bit.di.AppGraph
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.rawmode.DebugTools
import com.yet1other.bit.rawmode.RawSessionLayer

/** Debug build: raw mode and the debug deep links of the device tests (ADR-027). */
internal object BuildMode {
    val sessions: SessionLayerFactory = RawSessionLayer.factory

    fun debugLinks(graph: AppGraph): (String) -> Unit = DebugTools(graph.messaging, graph::diagnostics)::handle
}
