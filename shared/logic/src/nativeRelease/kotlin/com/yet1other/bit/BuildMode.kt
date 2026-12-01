package com.yet1other.bit

import com.yet1other.bit.di.AppGraph

/** Every build without the debug tools (Release, CI): no debug links. */
internal object BuildMode {
    fun debugLinks(graph: AppGraph): ((String) -> Unit) = {}
}
