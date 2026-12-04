package dev.bluehouse.enablevolte

internal val regionalOverlayLabelPaths = listOf(
    "/system" to "system",
    "/vendor" to "system/vendor",
    "/vendor/firmware" to "system/vendor/firmware",
    "/vendor/firmware/carrierconfig" to "system/vendor/firmware/carrierconfig",
    "/vendor/firmware/carrierconfig/cfg.db" to "system/vendor/firmware/carrierconfig/cfg.db",
)

/** The same chain for the modem's network-to-capability table (the 5G band capability patch). */
internal val capabilityOverlayLabelPaths = listOf(
    "/system" to "system",
    "/vendor" to "system/vendor",
    "/vendor/firmware" to "system/vendor/firmware",
    "/vendor/firmware/uecapconfig" to "system/vendor/firmware/uecapconfig",
    "/vendor/firmware/uecapconfig/ap_plmn_mapping.binarypb" to "system/vendor/firmware/uecapconfig/ap_plmn_mapping.binarypb",
)

/** Directory metadata is visible through OverlayFS, not only the replacement file's label. */
internal fun applyRegionalOverlayLabels(
    modulePath: String,
    paths: List<Pair<String, String>> = regionalOverlayLabelPaths,
    copyLabel: (reference: String, stagedPath: String) -> Boolean,
) {
    paths.forEach { (reference, relative) ->
        check(copyLabel(reference, "$modulePath/$relative")) {
            "Unable to preserve the live SELinux label for $reference; the module was not activated."
        }
    }
}
