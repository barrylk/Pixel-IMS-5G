package dev.bluehouse.enablevolte

/** Android's "Call over mobile network" preference (ImsMmTelManager.WIFI_MODE_CELLULAR_PREFERRED). */
internal const val WFC_MOBILE_PREFERRED = 1

/**
 * Turns Wi-Fi calling on without putting VoLTE at risk, and tells whether it is on.
 *
 * With "prefer Wi-Fi", which many carriers have as the default, a phone on Wi-Fi waits for a Wi-Fi
 * calling connection. Where the carrier has none, it then registers for no calling at all. So the
 * preference is set to the mobile network first, and the switch stays off if that did not work.
 * Someone who already uses Wi-Fi calling keeps their own choice.
 */
internal fun turnOnWifiCalling(isOn: () -> Boolean, mode: () -> Int, setMode: (Int) -> Unit, turnOn: () -> Unit): Boolean {
    if (isOn()) return true
    if (mode() != WFC_MOBILE_PREFERRED) setMode(WFC_MOBILE_PREFERRED)
    if (mode() != WFC_MOBILE_PREFERRED) return false
    turnOn()
    return isOn()
}
