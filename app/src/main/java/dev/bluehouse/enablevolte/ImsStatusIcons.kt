package dev.bluehouse.enablevolte

import com.android.internal.statusbar.IStatusBarService

/**
 * Draws the VoLTE and VoWiFi icons in the system status bar. The icons belong to Android, not to
 * the process that set them, so they stay when this app is closed and have to be taken away.
 *
 * Used by the root service (as root) and by [ImsStatusService] (as the shell, which Android lets
 * use the status bar as well).
 */
internal class ImsStatusIcons(
    private val iconPackage: String,
    private val statusBar: () -> IStatusBarService,
) {
    private var shown: ImsRegistration? = null
    private var unchanged = 0

    /** Touches the status bar only on a change, and now and then in case Android dropped the icons. */
    @Synchronized
    fun show(state: ImsRegistration) {
        if (state == shown && ++unchanged < REFRESH_AFTER) return
        val bar = statusBar()
        update(bar, SLOT_VOLTE, state.volte, R.drawable.ic_status_volte, "VoLTE active")
        update(bar, SLOT_VOWIFI, state.voWifi, R.drawable.ic_status_vowifi, "VoWiFi active")
        shown = state
        unchanged = 0
    }

    @Synchronized
    fun clear() {
        val bar = statusBar()
        update(bar, SLOT_VOLTE, false, 0, "")
        update(bar, SLOT_VOWIFI, false, 0, "")
        shown = null
    }

    private fun update(bar: IStatusBarService, slot: String, visible: Boolean, drawable: Int, description: String) {
        if (visible) {
            try {
                bar.setIcon(slot, iconPackage, drawable, 0, description)
            } catch (e: NoSuchMethodError) {
                HiddenApi.call(
                    bar,
                    "setIcon",
                    HiddenApi.Args(strings = listOf(slot, iconPackage, description), ints = listOf(drawable, 0)),
                )
            }
            bar.setIconVisibility(slot, true)
        } else {
            bar.setIconVisibility(slot, false)
            bar.removeIcon(slot)
        }
    }

    private companion object {
        const val SLOT_VOLTE = "pixelims_volte"
        const val SLOT_VOWIFI = "pixelims_vowifi"
        const val REFRESH_AFTER = 20
    }
}
