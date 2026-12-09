package com.yet1other.bit

import com.yet1other.bit.debugtools.DebugTools
import com.yet1other.bit.di.AppGraph

/** Debug build: the debug deep links of the device tests. */
internal object BuildMode {
    fun debugLinks(graph: AppGraph): (String) -> Unit =
        DebugTools(
            graph.messaging,
            graph::diagnostics,
            mark = graph::debugMark,
            dropLinks = graph::debugDropLinks,
            forceStuckReopen = graph::debugForceStuckReopen,
        )::handle
}
