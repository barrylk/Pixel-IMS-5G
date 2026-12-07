package dev.bluehouse.enablevolte

import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opens hidden-API access once per process.
 *
 * Android 17 warns when VMRuntime.setHiddenApiExemptions() runs more than once and says a future
 * release will ignore or reject repeated calls. Every entry point (activity, tiles, boot receiver,
 * persistence) used to call it, sometimes twice in a row; now the first caller does it and the
 * rest return immediately. A failure is logged instead of crashing the app.
 */
object HiddenApiAccess {
    private val done = AtomicBoolean(false)

    fun ensure() {
        if (!done.compareAndSet(false, true)) return
        runCatching { HiddenApiBypass.addHiddenApiExemptions("L", "I") }
            .onFailure { Log.w("HiddenApiAccess", "Hidden API exemptions were refused on this Android build", it) }
    }
}
