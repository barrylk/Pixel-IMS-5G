package dev.bluehouse.enablevolte.components

import dev.bluehouse.enablevolte.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.BandReport
import dev.bluehouse.enablevolte.FiveGFixAction
import dev.bluehouse.enablevolte.FiveGFixUiState
import dev.bluehouse.enablevolte.FiveGFixViewModel
import dev.bluehouse.enablevolte.FiveGFixPlanner
import dev.bluehouse.enablevolte.ReadinessRules
import dev.bluehouse.enablevolte.ui.theme.IosType

/** "Fix 5G on this device": the verdict, the one-tap fix and the manual patch options. */
@Composable
fun FiveGFixCard(viewModel: FiveGFixViewModel, carrierName: String) {
    val ui by viewModel.state.collectAsState()
    FiveGFixContent(
        ui = ui,
        carrierName = carrierName,
        onRequest = viewModel::request,
        onRefresh = viewModel::refresh,
        onDismiss = viewModel::dismissOutcome,
    )
    ui.confirming?.let { action ->
        AlertDialog(
            onDismissRequest = viewModel::cancel,
            title = { Text(confirmTitle(action)) },
            text = { Text(confirmText(action, ui)) },
            confirmButton = { TextButton(onClick = viewModel::confirm) { Text(confirmButton(action)) } },
            dismissButton = { TextButton(onClick = viewModel::cancel) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun FiveGFixContent(
    ui: FiveGFixUiState,
    carrierName: String,
    onRequest: (FiveGFixAction) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showManual by rememberSaveable { mutableStateOf(false) }
    val plan = ui.plan
    val report = plan?.report ?: BandReport.UNKNOWN
    val busy = ui.busy != null
    val shizukuNote = FiveGFixPlanner.shizukuNote(android.os.Build.DEVICE, ui.plmn)
    val title = when {
        ui.loading -> "Checking what this phone tells the tower…"
        !ui.rootMode -> FiveGFixPlanner.shizukuTitle(shizukuNote)
        ui.rebootNeeded || report == BandReport.FIX_PENDING_REBOOT -> "Reboot to finish the fix"
        report == BandReport.HIDDEN -> "This phone hides its 5G bands"
        report == BandReport.FIXED_BY_PATCH -> "5G bands fixed"
        report == BandReport.OWN_REPORT || report == BandReport.CARRIER_PROFILE -> "This phone reports its 5G bands"
        else -> "5G capability not checked"
    }
    val network = listOfNotNull(carrierName.ifBlank { null }, ui.plmn?.let { "${it.take(3)}-${it.drop(3)}" }).joinToString(" · ")

    HeroCard(
        title = title,
        eyebrow = "Fix 5G" + if (network.isNotBlank()) " · $network" else "",
        body = when {
            ui.loading -> "Reading the modem's capability table for this SIM."
            !ui.rootMode -> "Fix 5G turns on VoLTE, Wi-Fi calling, VoNR, the LTE+ icon, LTE+ and the Android 5G settings for this SIM. " +
                FiveGFixPlanner.shizukuMessage(shizukuNote)
            else -> plan?.explanation
        },
        footnote = "Proof on the network needs a 5G site: look for 5G NSA in Network, or run the Pixel 10 field run.",
    ) {
        Spacer(Modifier.size(8.dp))
        PrimaryPillButton(
            text = when (ui.busy) {
                FiveGFixAction.AUTO -> "Fixing 5G…"
                null -> "Fix 5G on this device"
                else -> "Working…"
            },
            onClick = { onRequest(FiveGFixAction.AUTO) },
            enabled = !busy && !ui.loading && ui.plmn != null,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!ui.rootMode) {
            val context = androidx.compose.ui.platform.LocalContext.current
            Spacer(Modifier.size(6.dp))
            TonalPillButton(
                "Open the root & 5G guide",
                { dev.bluehouse.enablevolte.UpdateManager.open(context, dev.bluehouse.enablevolte.pages.GUIDE_URL) },
                Modifier.fillMaxWidth(),
            )
        }
        if (ui.rebootNeeded) {
            Spacer(Modifier.size(6.dp))
            TonalPillButton("Reboot now", { onRequest(FiveGFixAction.REBOOT) }, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }

    if (ui.outcome.isNotEmpty()) {
        NoteBox(ui.outcome.joinToString("\n"), if (ui.outcome.any { it.startsWith("Stopped") }) StatusTone.DANGER else StatusTone.ACCENT)
        TonalPillButton("Dismiss", onDismiss, small = true)
    }

    GroupCard {
        ListRow(
            "Carrier settings",
            subtitle = "VoLTE, Wi-Fi calling, VoNR, LTE+ icon, LTE+ and 5G NSA + SA for this SIM. Works with or without root.",
            leading = { IconTile(AppIcons.SettingsSuggest, IosColors.blue) },
        ) { StatusPill("Always", StatusTone.ACCENT) }
        IconRowDivider()
        val carrier = ui.carrier
        ListRow(
            "Carrier database fix",
            subtitle = "The original fix (cfg.db): gives carriers without their own profile one with 5G. Pixel 6 to 10.",
            leading = { IconTile(AppIcons.Storage, IosColors.indigo) },
        ) {
            when {
                !ui.rootMode -> StatusPill("Root", StatusTone.NEUTRAL)
                carrier == null -> StatusPill("Unknown", StatusTone.NEUTRAL)
                carrier.removalPending -> StatusPill("Removing", StatusTone.WARNING)
                carrier.installed && carrier.active -> StatusPill("Active", StatusTone.SUCCESS)
                carrier.installed -> StatusPill("Reboot", StatusTone.WARNING)
                plan?.needsCarrierPatch == true -> StatusPill("Needed", StatusTone.WARNING)
                else -> StatusPill("Not available", StatusTone.NEUTRAL)
            }
        }
        IconRowDivider()
        val capability = ui.capability
        ListRow(
            "5G band patch",
            subtitle = "Lists your country under a 5G capability profile so the modem tells the tower its 5G bands. " +
                "Pixel 9 and 10 need it; Pixel 6 to 8 report their bands without it.",
            leading = { IconTile(AppIcons.Memory, IosColors.green) },
        ) {
            when {
                !ui.rootMode -> StatusPill("Root", StatusTone.NEUTRAL)
                capability == null || !capability.checked -> StatusPill("Unknown", StatusTone.NEUTRAL)
                capability.removalPending -> StatusPill("Removing", StatusTone.WARNING)
                capability.active -> StatusPill("Active", StatusTone.SUCCESS)
                capability.installed -> StatusPill("Reboot", StatusTone.WARNING)
                report == BandReport.HIDDEN -> StatusPill("Needed", StatusTone.DANGER)
                else -> StatusPill("Not needed", StatusTone.SUCCESS)
            }
        }
        IconRowDivider()
        ListRow(
            if (showManual) "Hide manual patches" else "Manual patches",
            subtitle = "Install both patches, one of them, or remove them",
            leading = { IconTile(AppIcons.Bolt, IosColors.orange) },
            onClick = { showManual = !showManual },
        ) {
            if (busy && ui.busy != FiveGFixAction.AUTO) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Chevron()
        }
    }

    if (showManual) {
        ManualPatches(ui, onRequest, onRefresh)
    }
}

@Composable
private fun ManualPatches(ui: FiveGFixUiState, onRequest: (FiveGFixAction) -> Unit, onRefresh: () -> Unit) {
    val busy = ui.busy != null || !ui.rootMode
    val carrier = ui.carrier
    val capability = ui.capability
    val capabilityPossible = FiveGFixPlanner.canInstallBandPatch(capability, ui.plmn)
    ContentCard {
        if (!ui.rootMode) {
            NoteBox("Manual patches need root (Magisk, KernelSU or APatch).", StatusTone.NEUTRAL)
        }
        if (capability?.checked == true && !capability.tablePresent) {
            NoteBox(
                "Install both works here too. This phone's modem reports its own 5G bands, so the carrier database fix is the part that " +
                    "changes something and the 5G band patch is skipped.",
                StatusTone.NEUTRAL,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryPillButton(
                "Install both patches",
                { onRequest(FiveGFixAction.BOTH_PATCHES) },
                Modifier.fillMaxWidth(),
                enabled = !busy && FiveGFixPlanner.canInstallBoth(carrier, capability, ui.plmn),
            )
            TonalPillButton(
                "Install carrier database fix only",
                { onRequest(FiveGFixAction.CARRIER_PATCH) },
                Modifier.fillMaxWidth(),
                enabled = !busy && carrier != null && (ReadinessRules.canInstallPatch(carrier) || ReadinessRules.canRevalidatePatch(carrier)),
            )
            TonalPillButton(
                "Install 5G band patch only",
                { onRequest(FiveGFixAction.CAPABILITY_PATCH) },
                Modifier.fillMaxWidth(),
                enabled = !busy && capabilityPossible,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalPillButton(
                    "Remove carrier fix",
                    { onRequest(FiveGFixAction.REMOVE_CARRIER_PATCH) },
                    Modifier.weight(1f),
                    enabled = !busy && carrier != null && ReadinessRules.canRemovePatch(carrier),
                    danger = true,
                    small = true,
                )
                TonalPillButton(
                    "Remove 5G band patch",
                    { onRequest(FiveGFixAction.REMOVE_CAPABILITY_PATCH) },
                    Modifier.weight(1f),
                    enabled = !busy && capability?.installed == true && !capability.removalPending,
                    danger = true,
                    small = true,
                )
            }
            QuietButton("Check again", onRefresh, Modifier.padding(start = 4.dp))
        }
        listOfNotNull(
            capability?.message?.takeIf { it.isNotBlank() }?.let { "5G band patch: $it" },
            capability?.patchedMccs?.takeIf { it.isNotEmpty() }?.let { "Countries added: ${it.joinToString(", ")}" },
            carrier?.message?.takeIf { it.isNotBlank() }?.let { "Carrier fix: $it" },
        ).forEach { Text(it, style = IosType.Footnote, color = IosColors.secondaryLabel) }
    }
}

private fun confirmTitle(action: FiveGFixAction) = when (action) {
    FiveGFixAction.AUTO -> "Fix 5G on this device?"
    FiveGFixAction.CARRIER_PATCH -> "Install the carrier database fix?"
    FiveGFixAction.CAPABILITY_PATCH -> "Install the 5G band patch?"
    FiveGFixAction.BOTH_PATCHES -> "Install both patches?"
    FiveGFixAction.REMOVE_CARRIER_PATCH -> "Remove the carrier database fix?"
    FiveGFixAction.REMOVE_CAPABILITY_PATCH -> "Remove the 5G band patch?"
    FiveGFixAction.REBOOT -> "Reboot now?"
}

private fun confirmButton(action: FiveGFixAction) = when (action) {
    FiveGFixAction.AUTO -> "Fix 5G"
    FiveGFixAction.REBOOT -> "Reboot"
    FiveGFixAction.REMOVE_CARRIER_PATCH, FiveGFixAction.REMOVE_CAPABILITY_PATCH -> "Remove"
    else -> "Install"
}

private fun confirmText(action: FiveGFixAction, ui: FiveGFixUiState): String {
    val plan = ui.plan
    val country = ui.plmn?.take(3) ?: "this SIM's country"
    return when (action) {
        FiveGFixAction.AUTO -> buildString {
            append(
                "This turns on VoLTE, Wi-Fi calling, VoNR, the LTE+ icon, LTE+ and 5G NSA + SA for this SIM, and allows LTE and 5G if one " +
                    "of them was off. Undo in Controls restores the previous network settings.",
            )
            if (ui.rootMode && plan != null) {
                if (plan.needsCarrierPatch) append("\n\nIt also installs the original carrier database fix.")
                if (plan.needsCapabilityPatch) append("\n\nThis phone hides its 5G bands, so it also installs the 5G band patch for MCC $country.")
                if (plan.needsCarrierPatch || plan.needsCapabilityPatch) {
                    append(" These are systemless modules you can remove here; the modem reads them after a reboot.")
                }
            }
        }
        FiveGFixAction.CARRIER_PATCH ->
            "Installs the original systemless cfg.db fix. Reboot afterwards. You can remove it here."
        FiveGFixAction.CAPABILITY_PATCH ->
            "Adds MCC $country to the modem's 5G capability profile with a systemless module. Verified on the Pixel 10 Pro XL in Sri Lanka; elsewhere it is a test. Reboot afterwards. You can remove it here."
        FiveGFixAction.BOTH_PATCHES -> if (ui.capability?.checked == true && !ui.capability.tablePresent) {
            "Installs the carrier database fix. This phone's modem reports its own 5G bands, so there is no 5G band patch to add. " +
                "Reboot afterwards. You can remove it here."
        } else {
            "Installs the original carrier database fix and the 5G band patch for MCC $country. Reboot afterwards. You can remove them here."
        }
        FiveGFixAction.REMOVE_CARRIER_PATCH -> "The stock carrier database returns after the next reboot."
        FiveGFixAction.REMOVE_CAPABILITY_PATCH -> "The stock capability table returns after the next reboot."
        FiveGFixAction.REBOOT -> "The phone restarts now so the modem loads the patches. Save anything open first."
    }
}
