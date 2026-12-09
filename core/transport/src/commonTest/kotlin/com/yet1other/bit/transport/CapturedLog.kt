package com.yet1other.bit.transport

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity

/** The log lines (and their throwables' text) Kermit writes while [capture] runs, from every source. */
internal class CapturedLog : LogWriter() {
    val lines = ArrayList<String>()

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        lines += if (throwable == null) message else "$message $throwable"
    }

    inline fun capture(block: () -> Unit) {
        val before = Logger.config.logWriterList
        Logger.setLogWriters(before + this)
        try {
            block()
        } finally {
            Logger.setLogWriters(before)
        }
    }
}
