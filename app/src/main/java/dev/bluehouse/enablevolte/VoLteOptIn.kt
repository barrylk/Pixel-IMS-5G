package dev.bluehouse.enablevolte

/**
 * Switches the platform's "VoIMS opt-in" together with the user's 4G calling switch.
 *
 * The two have to move together. With the opt-in on, Android stops falling back to the carrier's
 * default for the 4G calling switch and uses the stored value, which is "never set" on most SIMs
 * and counts as off. The opt-in alone would therefore turn VoLTE off instead of on, so it is taken
 * back when the switch cannot be turned on.
 */
internal class VoLteOptIn(
    private val readOptIn: () -> Boolean,
    private val writeOptIn: (Boolean) -> Unit,
    /** Turns the 4G calling switch on and returns its state afterwards. */
    private val turnOnCallingSwitch: () -> Boolean,
) {
    /**
     * Returns whether the phone now has the requested state. [onSet] is told whether this call
     * changed the opt-in, so an opt-in that was already there is never claimed as ours.
     * Turning VoLTE off leaves the user's 4G calling switch alone.
     */
    fun set(
        enabled: Boolean,
        onSet: (changed: Boolean) -> Unit = {},
    ): Boolean {
        val before = runCatching(readOptIn).getOrNull() ?: return false
        if (before != enabled && runCatching { writeOptIn(enabled) }.isFailure) return false
        if (enabled && !runCatching(turnOnCallingSwitch).getOrDefault(false)) {
            if (!before) runCatching { writeOptIn(false) }
            return false
        }
        val confirmed = runCatching(readOptIn).getOrNull() == enabled
        if (confirmed) onSet(before != enabled)
        return confirmed
    }
}
