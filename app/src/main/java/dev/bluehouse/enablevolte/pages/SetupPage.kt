package dev.bluehouse.enablevolte.pages

import android.app.Application
import android.telephony.SubscriptionInfo
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import dev.bluehouse.enablevolte.*
import dev.bluehouse.enablevolte.components.RegionalPatchCard
import dev.bluehouse.enablevolte.components.FiveGFixCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Opening page: the same reading surfaces and glass controls as the live monitor. */
@Composable
fun SetupPage(subscriptions: List<SubscriptionInfo>, navController: NavController, rootGranted: Boolean) {
    val context = LocalContext.current
    var selectedId by rememberSaveable { mutableIntStateOf(-1) }
    val subscription = subscriptions.firstOrNull { it.subscriptionId == selectedId } ?: subscriptions.firstOrNull()
    val patchVm: RegionalPatchViewModel? = if (rootGranted) viewModel(key = "regional-patch") else null
    val patchUi = patchVm?.state?.collectAsState()?.value
    val setupVm: SetupViewModel? = subscription?.let {
        viewModel(key = "setup-${it.subscriptionId}",
            factory = SetupViewModel.factory(context.applicationContext as Application, it.subscriptionId))
    }
    val ui = setupVm?.state?.collectAsState()?.value ?: SetupState(loading = false)
    val plmnOf: (SubscriptionInfo) -> String? = { sub ->
        val mcc = sub.mccString
        val mnc = sub.mncString
        if (mcc.isNullOrBlank() || mnc.isNullOrBlank()) null else mcc + mnc
    }
    val allPlmns = subscriptions.mapNotNull(plmnOf).distinct()
    val fixVm: FiveGFixViewModel? = subscription?.let {
        viewModel(key = "fix5g-${it.subscriptionId}-${plmnOf(it)}",
            factory = FiveGFixViewModel.factory(context.applicationContext as Application, it.subscriptionId, plmnOf(it), allPlmns))
    }
    val fixUi = fixVm?.state?.collectAsState()?.value
    val owner = LocalLifecycleOwner.current
    // Only while this page is on screen. The values go with the SIM they belong to.
    val live by produceState<LiveStatus?>(null, subscription?.subscriptionId, owner) {
        value = null
        val id = subscription?.subscriptionId ?: return@produceState
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = withContext(Dispatchers.IO) { LiveStatus.read(context.applicationContext, id) }
                delay(2_000)
            }
        }
    }
    LaunchedEffect(fixUi?.busy) {
        // A finished fix changes the setup checks and the patch card below.
        if (fixUi != null && fixUi.busy == null && fixUi.outcome.isNotEmpty()) {
            setupVm?.refresh()
            patchVm?.refresh()
        }
    }
    var seenPatch by remember(subscription?.subscriptionId) { mutableStateOf<RegionalModemPatchStatus?>(null) }
    LaunchedEffect(patchUi?.status) {
        val current = patchUi?.status ?: return@LaunchedEffect
        if (seenPatch != null && seenPatch != current) setupVm?.refresh()
        seenPatch = current
    }
    HomeDashboard(
        sims = subscriptions.map { HomeSim(it.subscriptionId, it.displayName?.toString()?.takeIf { it.isNotBlank() }
            ?: liveCarrierName(it.carrierName.toString(), "${it.mccString}${it.mncString}", "Mobile network"), it.simSlotIndex + 1) },
        selectedId = subscription?.subscriptionId,
        ui = ui,
        accessMode = PrivilegeManager.modeName(context),
        onSelectSim = { selectedId = it },
        onRefresh = { setupVm?.refresh(); patchVm?.refresh(); fixVm?.refresh() },
        onNavigate = { navController.navigate(it) },
        onDismissNote = { setupVm?.dismissNote() },
        live = live,
        onFix = { check ->
            when (check.fix) {
                FixAction.OPEN_BANDS -> navController.navigate("bands/${subscription?.subscriptionId}")
                FixAction.OPEN_EXPERT -> navController.navigate("config/${subscription?.subscriptionId}")
                FixAction.INSTALL_MODEM_PATCH -> patchVm?.requestConfirmation(RegionalPatchAction.INSTALL)
                else -> setupVm?.applyFix(check.fix)
            }
        },
        fixContent = fixVm?.let { vm ->
            {
                FiveGFixCard(vm, subscription?.carrierName?.toString().orEmpty())
            }
        },
        patchContent = patchVm?.let { vm ->
            { RegionalPatchCard(vm, compactWhenActive = false, liquidStyle = true, detailsAlwaysVisible = true) }
        },
    )
}
