package dev.bluehouse.enablevolte.pages

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import dev.bluehouse.enablevolte.components.OnLifecycleEvent
import dev.bluehouse.enablevolte.builtin.BuiltInAccess
import dev.bluehouse.enablevolte.builtin.BuiltInPairingService
import dev.bluehouse.enablevolte.builtin.BuiltInPhase
import dev.bluehouse.enablevolte.components.BottomBarSpacer
import dev.bluehouse.enablevolte.components.GroupCard
import dev.bluehouse.enablevolte.components.GroupLabel
import dev.bluehouse.enablevolte.components.HeroCard
import dev.bluehouse.enablevolte.components.IconRowDivider
import dev.bluehouse.enablevolte.components.IconTile
import dev.bluehouse.enablevolte.components.IosColors
import dev.bluehouse.enablevolte.components.ListRow
import dev.bluehouse.enablevolte.components.NoteBox
import dev.bluehouse.enablevolte.components.PrimaryPillButton
import dev.bluehouse.enablevolte.components.StatusPill
import dev.bluehouse.enablevolte.components.StatusTone
import dev.bluehouse.enablevolte.components.TonalPillButton
import dev.bluehouse.enablevolte.ui.icons.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private data class PhoneState(val developer: Boolean, val wifi: Boolean, val wireless: Boolean, val paired: Boolean)

private fun read(context: Context) = PhoneState(
    BuiltInAccess.developerOptionsOn(context),
    BuiltInAccess.onWifi(context),
    BuiltInAccess.wirelessDebuggingOn(context),
    BuiltInAccess.isPaired(context),
)

/** Opens Developer options with the Wireless debugging row highlighted, or where to unlock them. */
internal fun openDebuggingSettings(context: Context, developer: Boolean) {
    val key = "toggle_adb_wireless"
    val intent = Intent(if (developer) Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS else Settings.ACTION_DEVICE_INFO_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    if (developer) {
        intent.putExtra(":settings:fragment_args_key", key)
        intent.putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
    }
    runCatching { context.startActivity(intent) }.onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
}

@Composable
fun BuiltInSetupPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by BuiltInAccess.state.collectAsState()
    var phone by remember { mutableStateOf(read(context)) }
    var notificationsDenied by remember { mutableStateOf(false) }
    val running = state.phase == BuiltInPhase.RUNNING && BuiltInAccess.isRunning()
    val busy = state.phase == BuiltInPhase.PAIRING || state.phase == BuiltInPhase.STARTING

    fun pair() {
        notificationsDenied = false
        BuiltInPairingService.start(context)
        openDebuggingSettings(context, developer = true)
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pair() else notificationsDenied = true
    }

    fun startPairing() {
        val needed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needed) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else pair()
    }

    OnLifecycleEvent { _, event -> if (event == Lifecycle.Event.ON_RESUME) phone = read(context) }
    LaunchedEffect(state.phase) { phone = read(context) }

    Column(
        Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HeroCard(
            title = when {
                running -> "Built-in access is on"
                state.phase == BuiltInPhase.SEARCHING -> "Open the pairing dialog"
                state.phase == BuiltInPhase.NEEDS_CODE -> "Type the code in the notification"
                busy -> "Connecting…"
                else -> "No root, no other app"
            },
            eyebrow = "Built-in access",
            body = when {
                running -> "Pixel IMS 5G has its own access now. You can close this page."
                state.phase == BuiltInPhase.SEARCHING -> "In Settings, turn on Wireless debugging, open it and tap Pair device with pairing code."
                state.phase == BuiltInPhase.NEEDS_CODE -> "Leave the dialog open, pull down the notification shade and enter the 6 digits."
                busy -> "This takes a few seconds."
                else -> "Pair the app once with your phone's own Wireless debugging. It takes about a minute and does not change or unlock the phone."
            },
        )
        state.message?.let { NoteBox(it, StatusTone.DANGER) }
        if (notificationsDenied) {
            NoteBox("The code is typed into a notification, so this needs notifications. Allow them in the app's settings and try again.", StatusTone.WARNING)
        }

        if (!running) {
            GroupLabel("Steps")
            GroupCard {
                ListRow(
                    "Connect to Wi-Fi",
                    subtitle = "Needed while connecting, not afterwards",
                    leading = { IconTile(AppIcons.Wifi, IosColors.blue) },
                ) { Done(phone.wifi) }
                IconRowDivider()
                ListRow(
                    "Turn on Developer options",
                    subtitle = if (phone.developer) null else "If they are off: tap Build number 7 times in About phone, then come back",
                    leading = { IconTile(AppIcons.Build, IosColors.gray) },
                    onClick = if (phone.developer) null else ({ openDebuggingSettings(context, developer = false) }),
                ) { Done(phone.developer) }
                IconRowDivider()
                ListRow(
                    "Turn on Wireless debugging",
                    subtitle = "In Developer options. Choose Always allow on this network",
                    leading = { IconTile(AppIcons.CellTower, IosColors.green) },
                    onClick = { openDebuggingSettings(context, developer = true) },
                ) { Done(phone.wireless) }
                IconRowDivider()
                ListRow(
                    "Pair with the code",
                    subtitle = "Open Wireless debugging, tap Pair device with pairing code, and type the code into our notification",
                    leading = { IconTile(AppIcons.AdminPanelSettings, IosColors.indigo) },
                ) { Done(phone.paired) }
            }
            if (phone.paired) {
                PrimaryPillButton(
                    if (busy) "Connecting…" else "Start",
                    { scope.launch(Dispatchers.IO) { if (!BuiltInAccess.ensureRunning(context)) BuiltInAccess.start(context) } },
                    Modifier.fillMaxWidth(),
                    enabled = !busy && phone.wifi,
                )
                TonalPillButton("Pair again", ::startPairing, Modifier.fillMaxWidth(), enabled = !busy)
            } else {
                PrimaryPillButton(
                    if (busy) "Connecting…" else "Start pairing",
                    ::startPairing,
                    Modifier.fillMaxWidth(),
                    enabled = !busy && phone.wifi,
                )
            }
        } else {
            TonalPillButton("Turn off", { scope.launch(Dispatchers.IO) { BuiltInAccess.stop(context) } }, Modifier.fillMaxWidth(), danger = true)
        }
        NoteBox(
            (
                if (BuiltInAccess.canSwitchDebugging(context) || !BuiltInAccess.isPaired(context)) {
                    "You pair only once. Afterwards the app connects by itself when Wi-Fi is connected. On Android 18, turn Wireless debugging on first. "
                } else {
                    "You pair only once. On this Android version, turn Wireless debugging on when you want to change something; the app then connects by itself. "
                }
            ) +
                "Turning debugging off ends the access, not your settings: VoLTE stays on. " +
                "Only Pixel IMS 5G can use this access. To remove it, forget Pixel IMS 5G under Wireless debugging › Paired devices.",
            StatusTone.NEUTRAL,
        )
        BottomBarSpacer()
    }
}

@Composable
private fun Done(done: Boolean) {
    StatusPill(if (done) "Done" else "Check", if (done) StatusTone.SUCCESS else StatusTone.NEUTRAL)
}
