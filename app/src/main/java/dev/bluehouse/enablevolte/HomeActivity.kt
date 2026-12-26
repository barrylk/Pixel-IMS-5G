package dev.bluehouse.enablevolte

import dev.bluehouse.enablevolte.pages.openDebuggingSettings
import dev.bluehouse.enablevolte.pages.BuiltInSetupPage
import dev.bluehouse.enablevolte.builtin.BuiltInAccess
import dev.bluehouse.enablevolte.ui.icons.AppIcons
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telephony.SubscriptionInfo
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.components.NavBarState
import dev.bluehouse.enablevolte.components.LocalNavBar
import dev.bluehouse.enablevolte.components.IosNavBar
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.statusBarsPadding
import dev.bluehouse.enablevolte.components.LocalAppActions
import dev.bluehouse.enablevolte.components.GlassIconButton
import dev.bluehouse.enablevolte.components.AppActions
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.bluehouse.enablevolte.components.AppBackdrop
import dev.bluehouse.enablevolte.components.GlassDepth
import dev.bluehouse.enablevolte.components.InfoDialog
import dev.bluehouse.enablevolte.components.OnLifecycleEvent
import dev.bluehouse.enablevolte.components.WhatsNewDialog
import dev.bluehouse.enablevolte.components.liquidGlass
import dev.bluehouse.enablevolte.components.LocalBottomBarInset
import dev.bluehouse.enablevolte.components.LocalHazeState
import dev.bluehouse.enablevolte.components.appBackdropPaint
import dev.bluehouse.enablevolte.components.floatingGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.bluehouse.enablevolte.pages.About
import dev.bluehouse.enablevolte.pages.Bands
import dev.bluehouse.enablevolte.pages.CoffeePage
import dev.bluehouse.enablevolte.pages.Config
import dev.bluehouse.enablevolte.pages.ControlsHub
import dev.bluehouse.enablevolte.pages.DumpedConfig
import dev.bluehouse.enablevolte.pages.Editor
import dev.bluehouse.enablevolte.pages.FieldTestPage
import dev.bluehouse.enablevolte.pages.Home
import dev.bluehouse.enablevolte.pages.HowToUse
import dev.bluehouse.enablevolte.pages.MonitoringHub
import dev.bluehouse.enablevolte.pages.NetworkPage
import dev.bluehouse.enablevolte.pages.SetupPage
import dev.bluehouse.enablevolte.ui.theme.EnableVoLTETheme
import dev.bluehouse.enablevolte.ui.theme.LocalInstrument
import dev.bluehouse.enablevolte.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.lang.IllegalStateException

data class Screen(
    val route: String,
    val title: String,
    val icon: ImageVector,
)

val NavDestination.depth: Int get() = this.route?.let { route -> route.count { it == '/' } + 1 } ?: 0

class HomeActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_UPDATES = "open_updates"
        const val EXTRA_INSTALL_DOWNLOADED_UPDATE = "install_downloaded_update"
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            UpdateNotificationScheduler.initialize(this)
            NewYearGreeting.update(this)
        }
    private val unknownSourcesLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            continueDownloadedUpdateInstall()
        }
    private var navigationRequest by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        HiddenApiAccess.ensure()
        Festivity.refresh(this)
        enableEdgeToEdge()

        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.load(this@HomeActivity)) }
            EnableVoLTETheme(themeMode = themeMode, festival = Festivity.current?.festival) {
                AppBackdrop {
                    PixelIMSApp(
                        themeMode = themeMode,
                        onThemeModeChange = {
                            themeMode = it
                            ThemeMode.save(this@HomeActivity, it)
                        },
                        startDestination = if (intent.getBooleanExtra(EXTRA_OPEN_UPDATES, false)) {
                            "home/about"
                        } else {
                            "home"
                        },
                        navigationRequest = navigationRequest,
                        onNavigationRequestHandled = { navigationRequest = null },
                    )
                }
            }
        }
        configureUpdateNotifications()
        handleUpdateIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        BuiltInAccess.appOnScreen = true
        Festivity.refresh(this)
    }

    override fun onResume() {
        super.onResume()
        // Also after Android's battery question, which decides whether the alarm may be exact.
        NewYearGreeting.update(this)
    }

    override fun onStop() {
        BuiltInAccess.appOnScreen = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_UPDATES, false)) {
            intent.removeExtra(EXTRA_OPEN_UPDATES)
            navigationRequest = "home/about"
        } else {
            handleUpdateIntent(intent)
        }
    }

    private fun configureUpdateNotifications() {
        UpdateNotificationScheduler.initialize(this)
        if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val prefs = getSharedPreferences("github_updater", MODE_PRIVATE)
        val permissionPromptKey = "notification_permission_asked"
        if (prefs.getBoolean(permissionPromptKey, false)) return
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.update_notification_permission_title)
            .setMessage(R.string.update_notification_permission_message)
            .setPositiveButton(R.string.allow_notifications) { _, _ ->
                prefs.edit().putBoolean(permissionPromptKey, true).apply()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            .setNegativeButton(R.string.not_now) { _, _ ->
                prefs.edit().putBoolean(permissionPromptKey, true).apply()
            }
            .show()
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_INSTALL_DOWNLOADED_UPDATE, false) != true) return
        intent.removeExtra(EXTRA_INSTALL_DOWNLOADED_UPDATE)
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(this, R.string.install_permission_needed, Toast.LENGTH_LONG).show()
            unknownSourcesLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName"),
                ),
            )
        } else {
            continueDownloadedUpdateInstall()
        }
    }

    private fun continueDownloadedUpdateInstall() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            return
        }
        if (!UpdateManager.installDownloadedUpdate(this)) {
            Toast.makeText(this, R.string.installer_unavailable, Toast.LENGTH_LONG).show()
        }
    }
}

@Suppress("ktlint:standard:function-naming")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelIMSApp(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    startDestination: String = "home",
    navigationRequest: String? = null,
    onNavigationRequestHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val carrierModer = remember { CarrierModer(context.applicationContext) }
    val currentBackStackEntry by navController.currentBackStackEntryAsState()

    var subscriptions by rememberSaveable { mutableStateOf(listOf<SubscriptionInfo>()) }
    var showRecoveryDialog by rememberSaveable { mutableStateOf(false) }
    var selectedPrivilegeMode by rememberSaveable {
        mutableStateOf(PrivilegeManager.selectedMode(context)?.name)
    }
    var privilegeError by rememberSaveable { mutableStateOf<String?>(null) }
    var privilegeConnecting by rememberSaveable { mutableStateOf(false) }
    var shizukuProblem by remember { mutableStateOf<ShizukuProblem?>(null) }

    // Observable, unlike PrivilegeManager.isRootReady(): the regional patch card
    // on the home screen appears only once root is detected and granted.
    var rootGranted by remember { mutableStateOf(PrivilegeManager.isRootReady()) }
    val osDistribution = remember { OsDistributionDetector.detect(context) }
    var showShizukuRegionalWarning by rememberSaveable { mutableStateOf(false) }
    var askBackground by remember { mutableStateOf(BatteryAccess.shouldAsk(context)) }
    var whatsNew by remember { mutableStateOf(UpdateManager.changelogToShow(context)) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedPrivilegeMode, osDistribution.name) {
        if (selectedPrivilegeMode == PrivilegeMode.SHIZUKU.name) {
            val warningKey = "regional_warning_${Build.VERSION.INCREMENTAL}_${osDistribution.name}"
            val preferences = context.getSharedPreferences("pixel_ims_notices", Context.MODE_PRIVATE)
            if (!preferences.getBoolean(warningKey, false)) {
                showShizukuRegionalWarning = true
            }
        }
    }

    LaunchedEffect(navigationRequest) {
        navigationRequest?.let { route ->
            navController.navigate(route) {
                launchSingleTop = true
            }
            onNavigationRequestHandled()
        }
    }

    // The first read goes through the helper or the root service, which can take a moment.
    fun loadSims(failed: (Throwable) -> Unit) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { carrierModer.subscriptions } }
                .onSuccess { subscriptions = it }
                .onFailure(failed)
        }
    }

    // [askShizuku] is false where the user did not just do something, so a denied prompt is not shown again.
    fun loadApplication(askShizuku: Boolean = true) {
        val mode = PrivilegeManager.selectedMode(context) ?: return
        PrivilegeManager.activate(context, mode)
        if (mode == PrivilegeMode.ROOT && !PrivilegeManager.isRootReady()) {
            if (privilegeConnecting) return
            privilegeConnecting = true
            PrivilegeManager.connectRoot(context) { ready, error ->
                context.mainExecutor.execute {
                    privilegeConnecting = false
                    privilegeError = error
                    rootGranted = ready && PrivilegeManager.isRootReady()
                    if (ready) loadSims { privilegeError = it.message ?: "Unable to read telephony services as root" }
                }
            }
            return
        }
        if (mode == PrivilegeMode.ROOT) {
            rootGranted = true
            loadSims { privilegeError = it.message ?: "Unable to read telephony services as root" }
            return
        }
        rootGranted = false
        val builtIn = BuiltInAccess.isSelected(context)
        val problem = if (builtIn) BuiltInAccess.problem(context) else ShizukuAccess.check(context)
        shizukuProblem = problem
        // Its binder arrives through the listener below.
        if (builtIn && problem != null) scope.launch(Dispatchers.IO) { BuiltInAccess.ensureRunning(context.applicationContext) }
        when (problem?.issue) {
            null -> loadSims { Log.w("HomeActivity", "Shizuku is allowed but the SIMs could not be read", it) }
            // The answer arrives through the permission listener below.
            ShizukuIssue.NOT_ALLOWED -> if (askShizuku) {
                runCatching { Shizuku.requestPermission(0) }
                    .onFailure { Log.w("HomeActivity", "Shizuku went away before the prompt", it) }
            }
            else -> subscriptions = listOf()
        }
    }

    fun solveShizuku() {
        when (shizukuProblem?.issue) {
            null, ShizukuIssue.NOT_ALLOWED -> loadApplication()
            ShizukuIssue.NOT_INSTALLED -> UpdateManager.open(context, ShizukuAccess.downloadUrl())
            ShizukuIssue.BUILT_IN_NEEDS_DEBUGGING -> openDebuggingSettings(context, developer = true)
            ShizukuIssue.BUILT_IN_NOT_SET_UP, ShizukuIssue.BUILT_IN_STOPPED -> navController.navigate("home/built-in") { launchSingleTop = true }
            else -> {
                val launch = context.packageManager.getLaunchIntentForPackage(ShizukuAccess.PACKAGE)
                val useless = shizukuProblem?.issue == ShizukuIssue.DENIED && shizukuProblem?.outdatedForAndroid17 == true
                if (launch == null || useless) UpdateManager.open(context, ShizukuAccess.downloadUrl()) else context.startActivity(launch)
            }
        }
    }

    // One listener for the life of the screen. It used to be added on every
    // load and every refresh tap, and never removed, so each grant re-read the
    // subscriptions once per stale listener.
    DisposableEffect(Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            Log.d("HomeActivity", "Shizuku answered: granted=${grantResult == PackageManager.PERMISSION_GRANTED}")
            if (PrivilegeManager.selectedMode(context) == PrivilegeMode.SHIZUKU) loadApplication(askShizuku = false)
        }
        // Shizuku hands over its connection some time after the app has opened, later still when it
        // is started afterwards or runs on Android 17. A single look at launch used to miss it, and
        // then the permission was never requested.
        val received = Shizuku.OnBinderReceivedListener {
            context.mainExecutor.execute {
                if (PrivilegeManager.selectedMode(context) == PrivilegeMode.SHIZUKU) loadApplication()
            }
        }
        val dead = Shizuku.OnBinderDeadListener {
            context.mainExecutor.execute {
                if (PrivilegeManager.selectedMode(context) == PrivilegeMode.SHIZUKU) {
                    shizukuProblem = if (BuiltInAccess.isSelected(context)) BuiltInAccess.problem(context) else ShizukuAccess.check(context)
                }
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        Shizuku.addBinderReceivedListener(received)
        Shizuku.addBinderDeadListener(dead)
        onDispose {
            Shizuku.removeRequestPermissionResultListener(listener)
            Shizuku.removeBinderReceivedListener(received)
            Shizuku.removeBinderDeadListener(dead)
        }
    }

    OnLifecycleEvent { _, event ->
        if (event == Lifecycle.Event.ON_CREATE) {
            loadApplication()
        }
        // Back from Shizuku, where access may have been turned on.
        if (event == Lifecycle.Event.ON_RESUME && shizukuProblem != null) {
            loadApplication(askShizuku = false)
        }
    }
    LaunchedEffect(subscriptions, selectedPrivilegeMode, rootGranted) {
        // Root does this when its service connects; Shizuku has no such moment, so it happens here.
        if (subscriptions.isNotEmpty() && selectedPrivilegeMode == PrivilegeMode.SHIZUKU.name) {
            withContext(Dispatchers.IO) {
                runCatching { ShizukuBootReapply.reapplyOncePerBoot(context.applicationContext) }
                    .onFailure { Log.w("HomeActivity", "Unable to reapply the saved Shizuku settings", it) }
            }
        }
        if (selectedPrivilegeMode != null) {
            withContext(Dispatchers.IO) { ImsStatusBarController.apply(context.applicationContext) }
        }
    }
    if (selectedPrivilegeMode == null || privilegeError != null || privilegeConnecting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.choose_access_mode)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (privilegeConnecting) stringResource(R.string.connecting)
                        else privilegeError ?: stringResource(R.string.choose_access_mode_message),
                    )
                    Text(
                        "Pixel IMS 5G ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            // Three choices do not fit a dialog's button row, so they are stacked, easiest first.
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun choose(mode: PrivilegeMode, builtIn: Boolean) {
                        privilegeError = null
                        BuiltInAccess.select(context, builtIn)
                        selectedPrivilegeMode = mode.name
                        PrivilegeManager.activate(context, mode)
                        loadApplication()
                    }
                    Button(
                        enabled = !privilegeConnecting,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            choose(PrivilegeMode.SHIZUKU, builtIn = true)
                            if (!BuiltInAccess.isPaired(context)) navController.navigate("home/built-in") { launchSingleTop = true }
                        },
                    ) { Text(stringResource(R.string.use_built_in)) }
                    OutlinedButton(
                        enabled = !privilegeConnecting,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { choose(PrivilegeMode.ROOT, builtIn = false) },
                    ) {
                        Text(if (privilegeConnecting) stringResource(R.string.connecting) else stringResource(R.string.use_root))
                    }
                    OutlinedButton(
                        enabled = !privilegeConnecting,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { choose(PrivilegeMode.SHIZUKU, builtIn = false) },
                    ) { Text(stringResource(R.string.use_shizuku)) }
                }
            },
        )
    }
    if (
        selectedPrivilegeMode != null && privilegeError == null && !privilegeConnecting &&
        (selectedPrivilegeMode != PrivilegeMode.ROOT.name || rootGranted)
    ) {
        whatsNew?.let { changelog ->
            WhatsNewDialog(
                changelog = changelog,
                onDismiss = {
                    UpdateManager.markChangelogShown(context, BuildConfig.VERSION_NAME)
                    whatsNew = null
                },
            )
        }
    }
    if (
        whatsNew == null &&
        showShizukuRegionalWarning &&
        selectedPrivilegeMode == PrivilegeMode.SHIZUKU.name
    ) {
        InfoDialog(
            title = stringResource(R.string.shizuku_regional_limit_title),
            message = stringResource(
                R.string.shizuku_regional_limit_message,
                osDistribution.name,
            ),
            confirmLabel = stringResource(R.string.understood),
            onDismiss = {
                val warningKey =
                    "regional_warning_${Build.VERSION.INCREMENTAL}_${osDistribution.name}"
                context.getSharedPreferences("pixel_ims_notices", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(warningKey, true)
                    .apply()
                showShizukuRegionalWarning = false
            },
        )
    }
    if (askBackground && whatsNew == null && !showShizukuRegionalWarning && subscriptions.isNotEmpty()) {
        val root = selectedPrivilegeMode == PrivilegeMode.ROOT.name
        fun answered() {
            BatteryAccess.markAsked(context)
            askBackground = false
        }
        AlertDialog(
            onDismissRequest = ::answered,
            title = { Text(stringResource(R.string.background_title)) },
            text = {
                Text(
                    stringResource(
                        when {
                            root -> R.string.background_message_root
                            BuiltInAccess.isSelected(context) -> R.string.background_message_built_in
                            else -> R.string.background_message_shizuku
                        },
                    ),
                )
            },
            confirmButton = {
                Button(onClick = {
                    answered()
                    if (!root) scope.launch(Dispatchers.IO) { ImsStatusBarController.setEnabled(context.applicationContext, true) }
                    if (!BatteryAccess.isUnrestricted(context)) BatteryAccess.request(context)
                }) { Text(stringResource(R.string.background_allow)) }
            },
            dismissButton = {
                OutlinedButton(onClick = ::answered) { Text(stringResource(R.string.not_now)) }
            },
        )
    }
    if (showRecoveryDialog) {
        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text(stringResource(R.string.restore_reboot_title)) },
            text = { Text(stringResource(R.string.restore_reboot_message)) },
            confirmButton = {
                Button(onClick = {
                    showRecoveryDialog = false
                    scope.launch {
                        withContext(Dispatchers.IO) { carrierModer.restoreAllManagedSettingsAndReboot() }
                    }
                }) { Text(stringResource(R.string.restore_and_reboot)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRecoveryDialog = false }) { Text(stringResource(R.string.dismiss)) }
            },
        )
    }
    val hazeState = rememberHazeState()
    CompositionLocalProvider(LocalHazeState provides hazeState) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                // Tab pages carry their own large title and round glass buttons, as in the
                // concept; only deeper pages get a bar, with a glass back button.
                val route = currentBackStackEntry?.destination?.route
                if (route !in TAB_ROUTES) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (currentBackStackEntry?.destination?.depth?.let { it > 1 } == true) {
                            GlassIconButton(AppIcons.ArrowBack, "Go back", { navController.popBackStack() })
                        }
                        Text(
                            currentBackStackEntry?.destination?.label?.toString() ?: stringResource(R.string.app_name),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
            bottomBar = {
                val currentRoute = currentBackStackEntry?.destination?.route
                if (currentRoute in BAR_ROUTES) {
                    val currentDestination = currentBackStackEntry?.destination
                    val items = arrayListOf(
                        Screen("home", stringResource(R.string.home), AppIcons.Home),
                        Screen("controls", stringResource(R.string.controls), AppIcons.Tune),
                        Screen("network", stringResource(R.string.network), AppIcons.SignalCellularAlt),
                        Screen("field-test", stringResource(R.string.field_test_short), AppIcons.Science),
                        Screen("coffee", stringResource(R.string.coffee_tab), AppIcons.Coffee),
                    )
                    val inst = LocalInstrument.current
                    val barShape = RoundedCornerShape(30.dp)
                    val selectedIndex = items.indexOfFirst { screen ->
                        when (screen.route) {
                            "controls" -> currentRoute in setOf("controls", "config/{subId}", "bands/{subId}")
                            else -> currentDestination?.hierarchy?.any { it.route == screen.route } == true
                        }
                    }
                    val lensPosition by animateFloatAsState(
                        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
                        label = "nav lens",
                    )
                    // The floating glass tab bar from the concept: the chosen tab sits in a
                    // soft accent pill that slides between tabs.
                    val accent = MaterialTheme.colorScheme.primary
                    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 6.dp)) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                                .floatingGlass(barShape)
                                .padding(6.dp),
                        ) {
                            val slot = maxWidth / items.size
                            if (selectedIndex >= 0) {
                                Box(
                                    Modifier
                                        .offset(x = slot * lensPosition)
                                        .width(slot)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(if (inst.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)),
                                )
                            }
                            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                items.forEachIndexed { index, screen ->
                                    val selected = index == selectedIndex
                                    val tint by animateColorAsState(
                                        if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        label = "nav tint",
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(24.dp))
                                            .selectable(
                                                selected = selected,
                                                role = Role.Tab,
                                                onClick = {
                                                    navController.navigate(screen.route) {
                                                        popUpTo(navController.graph.findStartDestination().id) {
                                                            saveState = true
                                                        }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(screen.icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
                                        Spacer(Modifier.height(2.dp))
                                        // "Buy Me A Coffee!" takes two smaller lines; the others keep one.
                                        val long = screen.title.length > 12
                                        Text(
                                            if (long) screen.title.replaceFirst(" A ", "\nA ") else screen.title,
                                            fontSize = if (long) 9.sp else 10.5.sp,
                                            lineHeight = if (long) 10.sp else 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tint,
                                            textAlign = TextAlign.Center,
                                            maxLines = if (long) 2 else 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            // Tab pages scroll under the floating bar, which blurs them; other pages keep
            // the plain bottom inset. The backdrop is painted inside the blur source too.
            val barVisible = currentBackStackEntry?.destination?.route in BAR_ROUTES
            val onTab = currentBackStackEntry?.destination?.route in TAB_ROUTES
            val bottomInset = innerPadding.calculateBottomPadding()
            val navBar = remember { NavBarState() }
            Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().hazeSource(hazeState).appBackdropPaint()) {
                // Glass inside the blurred content falls back to its tinted body: an effect
                // must not sample the layer it is drawn into.
                val appearanceLabel = stringResource(
                    when (themeMode) {
                        ThemeMode.SYSTEM -> R.string.appearance_system
                        ThemeMode.LIGHT -> R.string.appearance_light
                        ThemeMode.DARK -> R.string.appearance_dark
                    },
                )
                CompositionLocalProvider(
                    LocalBottomBarInset provides if (barVisible) bottomInset else 0.dp,
                    LocalHazeState provides null,
                    LocalNavBar provides navBar,
                    LocalAppActions provides AppActions(
                        restoreAvailable = subscriptions.isNotEmpty(),
                        onRestore = { showRecoveryDialog = true },
                        appearanceLabel = appearanceLabel,
                        onCycleAppearance = { onThemeModeChange(themeMode.next()) },
                        onAbout = { navController.navigate("home/about") },
                        onReload = { loadApplication() },
                        shizukuProblem = shizukuProblem.takeIf { selectedPrivilegeMode == PrivilegeMode.SHIZUKU.name },
                        onSolveShizuku = { solveShizuku() },
                    ),
                ) {
                    // Tab pages run under the status bar and the blurred navigation bar; deeper
                    // pages push in from the right and pop back, as on iOS.
                    NavHost(
                        navController,
                        startDestination = startDestination,
                        Modifier.padding(top = if (onTab) 0.dp else innerPadding.calculateTopPadding(), bottom = if (barVisible) 0.dp else bottomInset),
                        enterTransition = {
                            if (targetState.destination.route in TAB_ROUTES && initialState.destination.route in TAB_ROUTES) {
                                fadeIn(tween(160))
                            } else {
                                slideInHorizontally(IosPush) { it }
                            }
                        },
                        exitTransition = {
                            if (targetState.destination.route in TAB_ROUTES && initialState.destination.route in TAB_ROUTES) {
                                fadeOut(tween(120))
                            } else {
                                slideOutHorizontally(IosPush) { -it / 3 } + fadeOut(IosPushFloat, targetAlpha = 0.6f)
                            }
                        },
                        popEnterTransition = { slideInHorizontally(IosPush) { -it / 3 } + fadeIn(IosPushFloat, initialAlpha = 0.6f) },
                        popExitTransition = { slideOutHorizontally(IosPush) { it } },
                    ) {
                        composable("home", context.resources.getString(R.string.setup)) {
                            SetupPage(subscriptions, navController, rootGranted)
                        }
                        // The old readiness overview is still reachable; Setup answers the
                        // narrower question most people open the app with.
                        composable("home/overview", context.resources.getString(R.string.home)) {
                            Home(navController)
                        }
                        composable("home/about", context.resources.getString(R.string.about)) {
                            About()
                        }
                        composable("home/built-in", context.resources.getString(R.string.built_in_access)) {
                            BuiltInSetupPage()
                        }
                        composable("home/how-to", context.resources.getString(R.string.how_to_use)) {
                            HowToUse()
                        }
                        composable("controls", context.resources.getString(R.string.controls)) {
                            ControlsHub(subscriptions, navController)
                        }
                        composable("network", context.resources.getString(R.string.network)) {
                            NetworkPage(subscriptions, navController)
                        }
                        // The deep diagnostics hub keeps its own route: the attach trace,
                        // physical channels and config diff are still reachable from Network.
                        composable("network/diagnostics", context.resources.getString(R.string.network_monitor)) {
                            MonitoringHub(subscriptions)
                        }
                        composable("field-test", context.resources.getString(R.string.field_test)) {
                            FieldTestPage(subscriptions)
                        }
                        composable("coffee", context.resources.getString(R.string.coffee_tab)) {
                            CoffeePage()
                        }
                        composable("config/{subId}", context.resources.getString(R.string.sim_config)) { entry ->
                            entry.arguments?.getString("subId")?.toIntOrNull()?.let { Config(navController, it) }
                        }
                        composable("config/{subId}/dump", context.resources.getString(R.string.config_dump_viewer)) { entry ->
                            entry.arguments?.getString("subId")?.toIntOrNull()?.let { DumpedConfig(context, it) }
                        }
                        composable("config/{subId}/edit", context.resources.getString(R.string.expert_mode)) { entry ->
                            entry.arguments?.getString("subId")?.toIntOrNull()?.let { Editor(it) }
                        }
                        composable("bands/{subId}", context.resources.getString(R.string.bands)) { entry ->
                            entry.arguments?.getString("subId")?.toIntOrNull()?.let { Bands(it, navController, rootGranted) }
                        }
                    }
                }
            }
            if (onTab) IosNavBar(navBar, hazeState)
            }
        }
    }
}

/** The iOS push curve: fast start, long gentle settle. */
private val IosPush = tween<IntOffset>(420, easing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f))
private val IosPushFloat = tween<Float>(420, easing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f))

/** The five tabs: they draw their own title row instead of a top bar. */
private val TAB_ROUTES = setOf("home", "controls", "network", "field-test", "coffee")

/** Routes that show the floating tab bar. */
private val BAR_ROUTES = setOf("home", "controls", "network", "field-test", "coffee", "config/{subId}", "bands/{subId}")

@Suppress("ktlint:standard:function-naming")
@Preview
@Composable
fun PixelIMSAppPreview() {
    EnableVoLTETheme {
        AppBackdrop {
            PixelIMSApp()
        }
    }
}
