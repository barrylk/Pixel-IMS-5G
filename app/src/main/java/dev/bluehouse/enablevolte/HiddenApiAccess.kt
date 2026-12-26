package dev.bluehouse.enablevolte

import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import org.lsposed.hiddenapibypass.LSPass
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opens hidden-API access once per process.
 *
 * Android 17 warns when VMRuntime.setHiddenApiExemptions() runs more than once and says a future
 * release will ignore or reject repeated calls. Calling it once here only avoids needless repeats;
 * it does NOT protect the app from that change: the platform reportedly makes the first call itself
 * (PR 30), so this one already counts as a repeat. If a release rejects it, the library's other
 * method is tried; if that fails too it is logged and the app opens, but hidden calls made in the
 * app process stop working.
 */
object HiddenApiAccess {
    private val done = AtomicBoolean(false)

    fun ensure() {
        if (!done.compareAndSet(false, true)) return
        val opened = runCatching { HiddenApiBypass.addHiddenApiExemptions("L", "I") }
            .onFailure { Log.w("HiddenApiAccess", "Hidden API exemptions were refused on this Android build", it) }
            .getOrDefault(false)
        if (opened) return
        // The same library's second way in, which does not depend on the first one being allowed.
        runCatching { check(LSPass.addHiddenApiExemptions("L", "I")) { "refused" } }
            .onFailure { Log.w("HiddenApiAccess", "The fallback was refused as well; privileged features will not work", it) }
    }
}
