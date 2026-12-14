package dev.bluehouse.enablevolte

import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opens hidden-API access once per process.
 *
 * Android 17 warns when VMRuntime.setHiddenApiExemptions() runs more than once and says a future
 * release will ignore or reject repeated calls. Calling it once here only avoids needless repeats;
 * it does NOT protect the app from that change: the platform reportedly makes the first call itself
 * (PR 30), so this one already counts as a repeat. If a future release rejects it, the failure is
 * logged and the app opens, but hidden calls made in the app process stop working. The way out is to
 * make those calls in the privileged helper instead: docs/plans/2.5-hidden-api.md.
 */
object HiddenApiAccess {
    private val done = AtomicBoolean(false)

    fun ensure() {
        if (!done.compareAndSet(false, true)) return
        runCatching { HiddenApiBypass.addHiddenApiExemptions("L", "I") }
            .onFailure { Log.w("HiddenApiAccess", "Hidden API exemptions were refused on this Android build", it) }
    }
}
