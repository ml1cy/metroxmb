package com.metrolist.android.xmb

import android.util.Log
import com.metrolist.shared.xmb.logs.XmbLogBook
import timber.log.Timber

/** Sends the app's Timber logging (shared `Logger` included) to the XMB's Logs page. Verbose lines are left out. */
object XmbLogTree : Timber.Tree() {
    override fun isLoggable(
        tag: String?,
        priority: Int,
    ): Boolean = priority >= Log.DEBUG

    override fun log(
        priority: Int,
        tag: String?,
        message: String,
        t: Throwable?,
    ) {
        val level =
            when (priority) {
                Log.DEBUG -> "DEBUG"
                Log.INFO -> "INFO"
                Log.WARN -> "WARN"
                else -> "ERROR"
            }
        // Timber already appends the stack trace to the message.
        XmbLogBook.add(level, tag ?: "App", message)
    }
}
