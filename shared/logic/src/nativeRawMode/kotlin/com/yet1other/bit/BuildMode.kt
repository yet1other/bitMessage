package com.yet1other.bit

import com.yet1other.bit.di.AppGraph
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.rawmode.DebugTools
import com.yet1other.bit.rawmode.RawSessionLayer
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.writeToFile

/** Xcode Debug (-Pbitmessage.rawMode=true): raw mode and the debug deep links (ADR-027). */
internal object BuildMode {
    val sessions: SessionLayerFactory = RawSessionLayer.factory

    fun debugLinks(graph: AppGraph): ((String) -> Unit) =
        DebugTools(graph.messaging, graph::diagnostics, ::writeReport)::handle

    /** Application Support/diagnostics.txt, read by `devicectl device copy from` in the device tests. */
    @OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
    private fun writeReport(text: String) {
        val dir = NSFileManager.defaultManager.URLsForDirectory(NSApplicationSupportDirectory, NSUserDomainMask)
            .firstOrNull()?.let { (it as platform.Foundation.NSURL).path } ?: return
        NSFileManager.defaultManager.createDirectoryAtPath(dir, true, null, null)
        NSString.create(string = text).writeToFile("$dir/diagnostics.txt", true, NSUTF8StringEncoding, null)
    }
}
