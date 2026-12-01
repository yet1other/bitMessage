package com.yet1other.bit

import com.yet1other.bit.di.AppGraph

/** Release build: no debug tools (checked by :androidApp:checkReleaseHasNoDebugTools). */
internal object BuildMode {
    fun debugLinks(graph: AppGraph): (String) -> Unit = {}
}
