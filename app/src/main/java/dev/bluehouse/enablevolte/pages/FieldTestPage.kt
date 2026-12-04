package dev.bluehouse.enablevolte.pages

import android.content.Intent
import android.telephony.SubscriptionInfo
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.FieldTestReporter
import dev.bluehouse.enablevolte.FieldTestResult
import dev.bluehouse.enablevolte.MobileRadioIsolation
import dev.bluehouse.enablevolte.MobileRadioIsolationSession
import dev.bluehouse.enablevolte.ModemLoggingStatus
import dev.bluehouse.enablevolte.Pixel10FieldRun
import dev.bluehouse.enablevolte.PrivilegeManager
import dev.bluehouse.enablevolte.PrivilegeMode
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.RadioLogCaptureResult
import dev.bluehouse.enablevolte.RadioLogDigest
import dev.bluehouse.enablevolte.RadioLogExport
import dev.bluehouse.enablevolte.SubscriptionModer
import dev.bluehouse.enablevolte.components.Panel
import dev.bluehouse.enablevolte.components.PremiumPageIntro
import dev.bluehouse.enablevolte.components.PremiumSectionLabel
import dev.bluehouse.enablevolte.components.PremiumStatusChip
import dev.bluehouse.enablevolte.components.StatusTone
import dev.bluehouse.enablevolte.uniqueName
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("ktlint:standard:function-naming")
@Composable
fun FieldTestPage(subscriptions: List<SubscriptionInfo>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedSubId by rememberSaveable { mutableStateOf(subscriptions.firstOrNull()?.subscriptionId ?: -1) }
    // Subscriptions can arrive (or change) after this page opens; never stay pinned to a missing SIM.
    LaunchedEffect(subscriptions) {
        if (subscriptions.none { it.subscriptionId == selectedSubId }) {
            selectedSubId = subscriptions.firstOrNull()?.subscriptionId ?: -1
        }
    }
    // Subscriptions arrive after the first frame, so a saved -1 must not pin the page to "no SIM".
    val selectedSubscription = subscriptions.firstOrNull { it.subscriptionId == selectedSubId } ?: subscriptions.firstOrNull()
    // Not saveable: the test's coroutine does not survive the page being recreated, and a
    // restored "running" flag would leave both start buttons disabled with nothing running.
    var runningMode by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0) }
    var result by remember { mutableStateOf<FieldTestResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var confirmAggressive by rememberSaveable { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun share(report: FieldTestResult) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, report.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_field_test)))
    }

    fun start(aggressive: Boolean) {
        val subscription = selectedSubscription ?: return
        if (activeJob?.isActive == true) return
        activeJob = scope.launch {
            runningMode = if (aggressive) "aggressive" else "standard"
            progress = 0
            error = null
            status = null
            result = null
            val moder = SubscriptionModer(context, subscription.subscriptionId)
            var pulseJob: Job? = null
            var restoreRootForce = false
            var restoreShizukuSnapshot = false
            var restoreShizukuBands = true
            var wifiIsolationSession: MobileRadioIsolationSession? = null
            try {
                status = context.getString(R.string.mobile_only_disabling_wifi)
                val isolation = withContext(Dispatchers.IO) {
                    MobileRadioIsolation.begin()
                }
                wifiIsolationSession = isolation.session
                check(isolation.active) { isolation.message }
                status = isolation.message
                if (aggressive) {
                    status = context.getString(R.string.aggressive_opening_gates)
                    withContext(Dispatchers.IO) {
                        if (PrivilegeManager.activeMode == PrivilegeMode.ROOT && PrivilegeManager.isRootReady()) {
                            val alreadyActive = moder.getRootForceReport().active
                            if (!alreadyActive) {
                                moder.applyRootForce()
                                restoreRootForce = true
                            }
                        } else {
                            val applied = moder.applyShizukuRegionalCompatibility()
                            restoreShizukuSnapshot = true
                            restoreShizukuBands = applied.limitations.none {
                                it.startsWith("Automatic bands unchanged")
                            }
                            if (!applied.applied && applied.failedGates.isNotEmpty()) {
                                error = context.getString(
                                    R.string.aggressive_partial,
                                    applied.failedGates.joinToString(),
                                )
                            }
                        }
                    }
                    status = context.getString(R.string.aggressive_testing)
                    pulseJob = launch(Dispatchers.IO) {
                        while (isActive) {
                            runCatching { sendConnectivityPulse() }
                            delay(10_000)
                        }
                    }
                }
                result = FieldTestReporter.capture(
                    context = context,
                    subscription = subscription,
                    modeLabel = if (aggressive) {
                        "Aggressive 5G test; temporary Android-side gates plus opt-in traffic"
                    } else {
                        "Standard diagnostic; radio policy unchanged; Wi-Fi temporarily disabled"
                    },
                    wifiIsolation = isolation.message,
                ) { completed, _ ->
                    progress = completed
                }
                status = context.getString(R.string.field_test_complete)
            } catch (_: CancellationException) {
                status = context.getString(R.string.aggressive_stopped)
            } catch (failure: Throwable) {
                error = failure.message ?: context.getString(R.string.field_test_failed)
            } finally {
                // Stop cancels this coroutine. Keep cleanup non-cancellable so a
                // cancelled traffic pulse cannot skip the radio-settings rollback.
                withContext(NonCancellable) {
                    pulseJob?.cancelAndJoin()
                    if (aggressive) {
                        status = context.getString(R.string.aggressive_restoring)
                        val restored = withContext(Dispatchers.IO) {
                            when {
                                restoreRootForce -> moder.restoreRootForce()
                                restoreShizukuSnapshot -> moder.undoLastChange(restoreBands = restoreShizukuBands)
                                else -> true
                            }
                        }
                        status = if (restored) {
                            context.getString(R.string.aggressive_restored)
                        } else {
                            context.getString(R.string.aggressive_restore_incomplete)
                        }
                    }
                    val wifiRestored = wifiIsolationSession?.restore() ?: true
                    if (!wifiRestored) {
                        error = context.getString(R.string.mobile_only_wifi_restore_failed)
                    }
                    runningMode = null
                    activeJob = null
                }
            }
        }
    }

    if (confirmAggressive) {
        AlertDialog(
            onDismissRequest = { confirmAggressive = false },
            title = { Text(stringResource(R.string.aggressive_confirm_title)) },
            text = { Text(stringResource(R.string.aggressive_confirm_message)) },
            confirmButton = {
                Button(onClick = {
                    confirmAggressive = false
                    start(aggressive = true)
                }) {
                    Text(stringResource(R.string.start_aggressive_test))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmAggressive = false }) {
                    Text(stringResource(R.string.dismiss))
                }
            },
        )
    }

    Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PremiumPageIntro(
            eyebrow = stringResource(R.string.premium_field_eyebrow),
            title = stringResource(R.string.premium_field_title),
            description = stringResource(R.string.premium_field_description),
        )
        PremiumSectionLabel(stringResource(R.string.sim_detected))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            subscriptions.forEach { subscription ->
                FilterChip(
                    selected = selectedSubscription?.subscriptionId == subscription.subscriptionId,
                    onClick = { if (runningMode == null) selectedSubId = subscription.subscriptionId },
                    label = { Text(subscription.uniqueName) },
                )
            }
        }

        if (Pixel10FieldRun.isSupportedDevice()) {
            Pixel10FieldRunPanel(
                subscription = selectedSubscription,
                otherTestRunning = runningMode != null && runningMode != P10_RUN_MODE,
                onRunningChange = { running -> runningMode = if (running) P10_RUN_MODE else null },
            )
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.Science, null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.standard_field_test), style = MaterialTheme.typography.titleLarge)
                    }
                    PremiumStatusChip(stringResource(R.string.premium_safe), StatusTone.SUCCESS)
                }
                Text(
                    stringResource(R.string.field_test_privacy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (runningMode == "standard") {
                    LinearProgressIndicator(
                        progress = { progress.toFloat() / FieldTestReporter.SAMPLE_COUNT },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    enabled = selectedSubscription != null && runningMode == null,
                    onClick = { start(aggressive = false) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (runningMode == "standard") {
                            stringResource(R.string.field_test_progress, progress, FieldTestReporter.SAMPLE_COUNT)
                        } else {
                            stringResource(R.string.start_field_test)
                        },
                    )
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.Bolt, null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(
                            stringResource(R.string.aggressive_5g_test),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    PremiumStatusChip(stringResource(R.string.premium_expert), StatusTone.WARNING)
                }
                Text(
                    stringResource(R.string.aggressive_5g_description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (runningMode == "aggressive") {
                    LinearProgressIndicator(
                        progress = { progress.toFloat() / FieldTestReporter.SAMPLE_COUNT },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    Button(
                        onClick = { activeJob?.cancel() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.stop_and_restore))
                    }
                    Text(stringResource(R.string.field_test_progress, progress, FieldTestReporter.SAMPLE_COUNT))
                } else {
                    Button(
                        enabled = selectedSubscription != null && runningMode == null,
                        onClick = { confirmAggressive = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.start_aggressive_test))
                    }
                }
                Text(
                    stringResource(R.string.aggressive_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        RadioLogCapturePanel()

        if (status != null || error != null) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    PremiumStatusChip(
                        label = if (error == null) {
                            stringResource(R.string.premium_active)
                        } else {
                            stringResource(R.string.premium_attention)
                        },
                        tone = if (error == null) StatusTone.ACCENT else StatusTone.DANGER,
                    )
                    status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        result?.let { report ->
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PremiumStatusChip(stringResource(R.string.field_test_complete), StatusTone.SUCCESS)
                    Text(
                        stringResource(R.string.field_test_saved, report.fileName),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(report.summary, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { share(report) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Text(stringResource(R.string.share_field_test))
                    }
                }
            }
        }
    }
}

/**
 * Root-only capture of the vendor RIL and modem logs that explain an EN-DC decision.
 *
 * The capture is read-only. Modem DM logging is a separate switch that changes one vendor
 * property, only after the user confirms. The archive is saved to
 * Downloads next to Field Test reports and can be shared from here.
 */
@Suppress("ktlint:standard:function-naming")
@Composable
private fun RadioLogCapturePanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rootReady = PrivilegeManager.activeMode == PrivilegeMode.ROOT && PrivilegeManager.isRootReady()
    var redact by rememberSaveable { mutableStateOf(true) }
    // Not saveable, like the field test: the capture coroutine does not survive recreation.
    var busy by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<RadioLogCaptureResult?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var includeModem by rememberSaveable { mutableStateOf(false) }
    var modemStatus by remember { mutableStateOf<ModemLoggingStatus?>(null) }
    var modemBusy by remember { mutableStateOf(false) }
    var modemMessage by remember { mutableStateOf<String?>(null) }
    var confirmModem by remember { mutableStateOf(false) }
    val modemState = modemStatus?.state
    val modemSupported = modemState != null && modemState != RadioLogDigest.ModemLoggingState.UNSUPPORTED
    val modemOn = modemState == RadioLogDigest.ModemLoggingState.RUNNING ||
        modemState == RadioLogDigest.ModemLoggingState.STARTING

    LaunchedEffect(rootReady) {
        if (rootReady) modemStatus = runCatching { RadioLogExport.modemLoggingStatus() }.getOrNull()
    }

    fun switchModemLogging(enable: Boolean) {
        modemBusy = true
        modemMessage = null
        scope.launch {
            try {
                val status = RadioLogExport.setModemLogging(enable)
                modemStatus = status
                modemMessage = status.message.ifBlank { null }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                modemMessage = failure.message ?: failure.javaClass.simpleName
            } finally {
                modemBusy = false
            }
        }
    }

    if (confirmModem) {
        AlertDialog(
            onDismissRequest = { confirmModem = false },
            title = { Text(stringResource(R.string.modem_logging_confirm_title)) },
            text = { Text(stringResource(R.string.modem_logging_confirm_text)) },
            confirmButton = {
                Button(onClick = {
                    confirmModem = false
                    switchModemLogging(true)
                }) {
                    Text(stringResource(R.string.modem_logging_confirm))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmModem = false }) {
                    Text(stringResource(R.string.modem_logging_cancel))
                }
            },
        )
    }

    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.radio_logs_title), style = MaterialTheme.typography.titleLarge)
                }
                PremiumStatusChip(stringResource(R.string.radio_logs_root_chip), StatusTone.ACCENT)
            }
            Text(
                stringResource(R.string.radio_logs_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.radio_logs_redact), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.radio_logs_redact_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = redact, enabled = !busy, onCheckedChange = { redact = it })
            }
            if (!redact) {
                Text(
                    stringResource(R.string.radio_logs_unredacted_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (rootReady) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.modem_logging_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.modem_logging_summary, modemStatus?.directory?.ifBlank { null } ?: "/data/vendor/slog"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(
                                R.string.modem_logging_state,
                                stringResource(
                                    when (modemState) {
                                        null -> R.string.modem_logging_state_unknown
                                        RadioLogDigest.ModemLoggingState.UNSUPPORTED -> R.string.modem_logging_state_unsupported
                                        RadioLogDigest.ModemLoggingState.OFF -> R.string.modem_logging_state_off
                                        RadioLogDigest.ModemLoggingState.STARTING -> R.string.modem_logging_state_starting
                                        RadioLogDigest.ModemLoggingState.RUNNING -> R.string.modem_logging_state_running
                                        RadioLogDigest.ModemLoggingState.STOPPING -> R.string.modem_logging_state_stopping
                                    },
                                ),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        modemStatus?.takeIf { modemSupported }?.let { status ->
                            Text(
                                stringResource(R.string.modem_logging_files, status.files, Formatter.formatShortFileSize(context, status.bytes)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = modemOn,
                        enabled = modemSupported && !busy && !modemBusy,
                        onCheckedChange = { want -> if (want) confirmModem = true else switchModemLogging(false) },
                    )
                }
                if (modemBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                modemMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.modem_logging_include), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.modem_logging_include_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = includeModem && modemSupported,
                        enabled = modemSupported && !busy,
                        onCheckedChange = { includeModem = it },
                    )
                }
                if (includeModem && modemSupported) {
                    Text(
                        stringResource(R.string.modem_logging_include_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(
                enabled = rootReady && !busy,
                onClick = {
                    busy = true
                    captureError = null
                    capture = null
                    scope.launch {
                        try {
                            capture = RadioLogExport.capture(context, redact, includeModem && modemSupported)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Throwable) {
                            captureError = failure.message ?: failure.javaClass.simpleName
                        } finally {
                            busy = false
                            modemStatus = runCatching { RadioLogExport.modemLoggingStatus() }.getOrNull() ?: modemStatus
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (busy) R.string.radio_logs_capturing else R.string.radio_logs_capture))
            }
            if (!rootReady) {
                Text(
                    stringResource(R.string.radio_logs_root_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            captureError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            capture?.let { result ->
                PremiumStatusChip(stringResource(R.string.field_test_complete), StatusTone.SUCCESS)
                Text(
                    stringResource(
                        R.string.radio_logs_saved,
                        result.fileName,
                        result.fileCount,
                        Formatter.formatShortFileSize(context, result.bytes),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (result.bootTime.isNotBlank()) {
                    Text(
                        stringResource(R.string.radio_logs_last_boot, result.bootTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (result.rilFiles == 0) {
                    Text(
                        stringResource(R.string.radio_logs_no_ril, result.rilDirectory),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(stringResource(R.string.radio_logs_endc_events), style = MaterialTheme.typography.titleSmall)
                if (result.endcEvents.isEmpty()) {
                    Text(
                        stringResource(R.string.radio_logs_endc_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    result.endcEvents.takeLast(8).forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
                if (result.uecap.isNotEmpty()) {
                    Text(stringResource(R.string.radio_logs_uecap), style = MaterialTheme.typography.titleSmall)
                    result.uecap.takeLast(4).forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
                if (result.modemFiles > 0) {
                    Text(
                        stringResource(
                            R.string.modem_logging_captured,
                            result.modemFiles,
                            Formatter.formatShortFileSize(context, result.modemBytes),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (modemOn) {
                    Text(
                        stringResource(R.string.modem_logging_turn_off_reminder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (result.skipped > 0) {
                    Text(
                        stringResource(R.string.radio_logs_skipped, result.skipped),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, result.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.radio_logs_share)))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Text(stringResource(R.string.radio_logs_share))
                }
            }
        }
    }
}

private const val P10_RUN_MODE = "p10-run"

/**
 * The one-button Pixel 10 5G field run: modem log, Wi-Fi off, temporary 5G gates, airplane
 * re-attach, five minutes of sampling with three speed tests, radio logs, one ZIP.
 * Root only; everything it changes is restored when it ends or the user presses Stop.
 */
@Suppress("ktlint:standard:function-naming")
@Composable
private fun Pixel10FieldRunPanel(
    subscription: SubscriptionInfo?,
    otherTestRunning: Boolean,
    onRunningChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rootReady = PrivilegeManager.activeMode == PrivilegeMode.ROOT && PrivilegeManager.isRootReady()
    var job by remember { mutableStateOf<Job?>(null) }
    var phase by remember { mutableStateOf<String?>(null) }
    var elapsed by remember { mutableStateOf(0) }
    var outcome by remember { mutableStateOf<Pixel10FieldRun.RunResult?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val running = job?.isActive == true

    fun start() {
        val sub = subscription ?: return
        if (running) return
        outcome = null
        failure = null
        elapsed = 0
        onRunningChange(true)
        // A 6-minute run must not be paused by the screen going off.
        view.keepScreenOn = true
        job = scope.launch {
            try {
                outcome = Pixel10FieldRun.run(context, sub) { progress ->
                    phase = progress.phase
                    elapsed = progress.elapsedSeconds
                }
            } catch (_: CancellationException) {
                failure = context.getString(R.string.p10_run_stopped)
            } catch (error: Throwable) {
                failure = error.message ?: error.javaClass.simpleName
            } finally {
                view.keepScreenOn = false
                phase = null
                job = null
                onRunningChange(false)
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.p10_run_confirm_title)) },
            text = { Text(stringResource(R.string.p10_run_confirm_text)) },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    start()
                }) { Text(stringResource(R.string.p10_run_start)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirm = false }) { Text(stringResource(R.string.dismiss)) }
            },
        )
    }

    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Speed, null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.p10_run_title), style = MaterialTheme.typography.titleLarge)
                }
                PremiumStatusChip(stringResource(R.string.p10_run_chip), StatusTone.ACCENT)
            }
            Text(
                stringResource(R.string.p10_run_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (running) {
                LinearProgressIndicator(
                    progress = { (elapsed.toFloat() / Pixel10FieldRun.ESTIMATED_TOTAL_SECONDS).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.p10_run_elapsed, elapsed / 60, elapsed % 60),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
                phase?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
                Button(onClick = { job?.cancel() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.stop_and_restore))
                }
            } else {
                Button(
                    enabled = rootReady && subscription != null && !otherTestRunning,
                    onClick = { confirm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.p10_run_start))
                }
                if (!rootReady) {
                    Text(
                        stringResource(R.string.p10_run_root_only),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            outcome?.let { result ->
                PremiumStatusChip(stringResource(R.string.field_test_complete), StatusTone.SUCCESS)
                Text(stringResource(R.string.p10_run_saved, result.fileName), style = MaterialTheme.typography.titleMedium)
                Text(result.summary, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                result.speeds.forEach { speed ->
                    Text(
                        if (speed.error != null) {
                            "${speed.label} ${speed.startedAt}: ${speed.error}"
                        } else {
                            "${speed.label} ${speed.startedAt}: ↓ ${speed.downMbps?.let { "%.1f".format(it) } ?: "?"} " +
                                "↑ ${speed.upMbps?.let { "%.1f".format(it) } ?: "?"} Mbps, ${speed.latencyMs ?: "?"} ms"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Text(
                    stringResource(R.string.p10_run_modem_bytes, Formatter.formatShortFileSize(context, result.modemBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.modemBytes > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                result.warnings.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, result.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.p10_run_share)))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Text(stringResource(R.string.p10_run_share))
                }
            }
        }
    }
}

private fun sendConnectivityPulse() {
    val connection = URL("https://connectivitycheck.gstatic.com/generate_204")
        .openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = 4_000
        connection.readTimeout = 4_000
        connection.useCaches = false
        connection.inputStream.use { it.read() }
    } finally {
        connection.disconnect()
    }
}
