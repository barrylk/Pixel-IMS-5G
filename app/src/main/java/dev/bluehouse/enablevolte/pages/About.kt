package dev.bluehouse.enablevolte.pages

import dev.bluehouse.enablevolte.BatteryAccess
import dev.bluehouse.enablevolte.Festivity
import dev.bluehouse.enablevolte.builtin.BuiltInAccess
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDate
import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.BuildConfig
import dev.bluehouse.enablevolte.ImsStatusBarController
import dev.bluehouse.enablevolte.PrivilegeManager
import dev.bluehouse.enablevolte.PrivilegeMode
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.ReleaseInfo
import dev.bluehouse.enablevolte.UpdateDownloadProgress
import dev.bluehouse.enablevolte.UpdateManager
import dev.bluehouse.enablevolte.components.BrandBlue
import dev.bluehouse.enablevolte.components.BuiltBy
import dev.bluehouse.enablevolte.components.Chevron
import dev.bluehouse.enablevolte.components.ClearSwitch
import dev.bluehouse.enablevolte.components.ContentCard
import dev.bluehouse.enablevolte.components.GroupCard
import dev.bluehouse.enablevolte.components.GroupLabel
import dev.bluehouse.enablevolte.components.IconRowDivider
import dev.bluehouse.enablevolte.components.IconTile
import dev.bluehouse.enablevolte.components.IosColors
import dev.bluehouse.enablevolte.components.ListRow
import dev.bluehouse.enablevolte.components.MeterBar
import dev.bluehouse.enablevolte.components.NnMark
import dev.bluehouse.enablevolte.components.NoteBox
import dev.bluehouse.enablevolte.components.PageEnd
import dev.bluehouse.enablevolte.components.PrimaryPillButton
import dev.bluehouse.enablevolte.components.RowValue
import dev.bluehouse.enablevolte.components.StatusTone
import dev.bluehouse.enablevolte.components.TonalPillButton
import dev.bluehouse.enablevolte.components.WhatsNewDialog
import dev.bluehouse.enablevolte.ui.icons.AppIcons
import dev.bluehouse.enablevolte.ui.theme.IosType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GITHUB_PROFILE = "https://github.com/barrylk"
private const val FACEBOOK_PROFILE = "https://www.facebook.com/nirmalafromslk/"
private const val WEBSITE = "https://nirmala.is-a.dev/"
private const val LINKEDIN = "https://linkedin.com/in/nadeejanirmala"
private const val UPSTREAM_PROJECT = "https://github.com/kyujin-cho/pixel-volte-patch"
private const val MODEM_PATCH_REFERENCE = "https://github.com/vchikalkin/Pixel-Modem-Fix"
private const val GPL = "https://www.gnu.org/licenses/gpl-3.0.html"

/** The "Built By Nadeeja Nirmala" WhatsApp channel: releases and news about the app. */
const val WHATSAPP_CHANNEL_URL = "https://whatsapp.com/channel/0029VbES34PHgZWYzGgBZE46"
val WhatsAppGreen = Color(0xFF25D366)

/** The Pixel IMS 5G root and 5G guide (firmware, rooting, Play Integrity, Fix 5G). */
const val GUIDE_URL = "https://barrylk.github.io/pixel-ims-5g-guide/"

@Composable
fun About() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by rememberSaveable { mutableStateOf(false) }
    var status by rememberSaveable { mutableStateOf(context.getString(R.string.update_not_checked)) }
    var release by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadId by rememberSaveable { mutableStateOf(UpdateManager.activeDownloadId(context)) }
    var downloadProgress by remember { mutableStateOf<UpdateDownloadProgress?>(null) }
    var showCurrentChangelog by rememberSaveable { mutableStateOf(false) }
    var statusIndicatorsEnabled by rememberSaveable { mutableStateOf(ImsStatusBarController.isEnabled(context)) }
    var unrestricted by remember { mutableStateOf(BatteryAccess.isUnrestricted(context)) }
    LifecycleResumeEffect(Unit) {
        // Back from Android's battery question.
        unrestricted = BatteryAccess.isUnrestricted(context)
        onPauseOrDispose {}
    }
    val currentChangelog = remember { UpdateManager.currentChangelog(context) }
    val open: (String) -> Unit = { UpdateManager.open(context, it) }

    fun checkUpdates() {
        checking = true
        scope.launch {
            try {
                val latest = withContext(Dispatchers.IO) { UpdateManager.latestRelease() }
                release = latest
                status = if (UpdateManager.isNewer(latest.version)) {
                    context.getString(R.string.update_available, latest.version)
                } else {
                    context.getString(R.string.up_to_date, BuildConfig.VERSION_NAME)
                }
            } catch (e: Exception) {
                status = context.getString(R.string.update_check_failed, e.message ?: "Unknown error")
            } finally {
                checking = false
            }
        }
    }

    LaunchedEffect(Unit) { checkUpdates() }
    LaunchedEffect(downloadId) {
        if (downloadId < 0) return@LaunchedEffect
        while (true) {
            val progress = withContext(Dispatchers.IO) { UpdateManager.downloadProgress(context, downloadId) }
            downloadProgress = progress
            if (progress == null || progress.status == DownloadManager.STATUS_SUCCESSFUL || progress.status == DownloadManager.STATUS_FAILED) break
            delay(500)
        }
    }

    Column(
        modifier = Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Brand: the NN mark, the product and its maker.
        ContentCard {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                NnMark(width = 132.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    buildAnnotatedString {
                        append("Pixel IMS ")
                        withStyle(SpanStyle(color = BrandBlue)) { append("5G") }
                    },
                    style = IosType.Title1,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                BuiltBy()
                Spacer(Modifier.height(8.dp))
                Text(
                    "Version ${BuildConfig.VERSION_NAME} · IMS, 5G and radio tools for Google Tensor Pixels",
                    style = IosType.Footnote,
                    color = IosColors.secondaryLabel,
                    textAlign = TextAlign.Center,
                )
            }
        }

        GroupLabel("Guide")
        GroupCard {
            ListRow(
                "Root & 5G guide",
                subtitle = "Find your firmware, root with Magisk or KernelSU Next, check Play Integrity and set up 5G",
                onClick = { open(GUIDE_URL) },
                leading = { IconTile(AppIcons.MenuBook, IosColors.blue) },
            ) { Icon(AppIcons.ExternalLink, null, tint = IosColors.tertiaryLabel) }
        }

        GroupLabel(stringResource(R.string.privileged_access))
        GroupCard {
            ListRow(
                stringResource(R.string.current_access_mode),
                leading = { IconTile(AppIcons.AdminPanelSettings, IosColors.indigo) },
            ) {
                RowValue(
                    PrivilegeManager.selectedMode(context)?.let { PrivilegeManager.modeName(context) }
                        ?: stringResource(R.string.not_selected),
                )
            }
            IconRowDivider()
            ListRow(
                stringResource(R.string.change_access_mode),
                onClick = {
                    PrivilegeManager.clearMode(context)
                    (context as? Activity)?.recreate()
                },
                leading = { IconTile(AppIcons.Refresh, IosColors.gray) },
            ) { Chevron() }
        }

        GroupLabel(stringResource(R.string.status_bar_indicators))
        GroupCard {
            ListRow(
                stringResource(R.string.status_bar_indicators_toggle),
                subtitle = stringResource(
                    when {
                        PrivilegeManager.selectedMode(context) == PrivilegeMode.ROOT -> R.string.status_bar_indicators_description
                        BuiltInAccess.isSelected(context) -> R.string.status_bar_indicators_description_built_in
                        else -> R.string.status_bar_indicators_description_shizuku
                    },
                ),
                leading = { IconTile(AppIcons.Signal, IosColors.green) },
            ) {
                ClearSwitch(statusIndicatorsEnabled, {
                    statusIndicatorsEnabled = it
                    scope.launch(Dispatchers.IO) { ImsStatusBarController.setEnabled(context.applicationContext, it) }
                })
            }
            IconRowDivider()
            ListRow(
                "Unrestricted battery use",
                subtitle = if (unrestricted) {
                    "On. Android will not stop the app in the background."
                } else {
                    "Off. Android may stop the app in the background, and the VoLTE icon with it. Tap to allow."
                },
                onClick = if (unrestricted) null else ({ BatteryAccess.request(context) }),
                leading = { IconTile(AppIcons.Bolt, IosColors.orange) },
            ) { if (unrestricted) RowValue("On") else Chevron() }
        }

        if (Festivity.seasonOn(LocalDate.now()) != null) {
            GroupLabel("Season")
            GroupCard {
                ListRow(
                    "Christmas and New Year look",
                    subtitle = "Festive colours and a greeting on Home, until 7 January",
                    leading = { IconTile(AppIcons.AutoAwesome, IosColors.red) },
                ) { ClearSwitch(Festivity.current != null, { Festivity.setEnabled(context, it) }) }
            }
        }

        GroupLabel(stringResource(R.string.developer))
        GroupCard {
            ListRow(
                "WhatsApp channel",
                subtitle = "Updates and news about the app",
                onClick = { open(WHATSAPP_CHANNEL_URL) },
                leading = { IconTile(AppIcons.WhatsApp, WhatsAppGreen) },
            ) { Chevron() }
            IconRowDivider()
            ListRow("Website", subtitle = "nirmala.is-a.dev", onClick = { open(WEBSITE) }, leading = { IconTile(AppIcons.Globe, IosColors.blue) }) { Chevron() }
            IconRowDivider()
            ListRow("GitHub", subtitle = "barrylk", onClick = { open(GITHUB_PROFILE) }, leading = { IconTile(AppIcons.Github, Color(0xFF24292F)) }) { Chevron() }
            IconRowDivider()
            ListRow("Facebook", subtitle = "nirmalafromslk", onClick = { open(FACEBOOK_PROFILE) }, leading = { IconTile(AppIcons.Facebook, Color(0xFF1877F2)) }) { Chevron() }
            IconRowDivider()
            ListRow("LinkedIn", subtitle = "nadeejanirmala", onClick = { open(LINKEDIN) }, leading = { IconTile(AppIcons.Linkedin, Color(0xFF0A66C2)) }) { Chevron() }
            IconRowDivider()
            ListRow(
                stringResource(R.string.report_bug),
                onClick = { open(UpdateManager.ISSUES_URL) },
                leading = { IconTile(AppIcons.Bug, IosColors.red) },
            ) { Chevron() }
        }

        SpecialThanks()

        GroupLabel(stringResource(R.string.updates))
        GroupCard {
            ListRow(stringResource(R.string.installed_version), leading = { IconTile(AppIcons.Package, IosColors.gray) }) {
                RowValue(BuildConfig.VERSION_NAME)
            }
            currentChangelog?.let {
                IconRowDivider()
                ListRow(
                    stringResource(R.string.view_whats_new, it.version),
                    onClick = { showCurrentChangelog = true },
                    leading = { IconTile(AppIcons.AutoAwesome, IosColors.orange) },
                ) { Chevron() }
            }
            IconRowDivider()
            ListRow(stringResource(R.string.update_status), subtitle = status, leading = { IconTile(AppIcons.Download, IosColors.blue) })
            IconRowDivider()
            ListRow(
                stringResource(R.string.update_notification_settings),
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
                leading = { IconTile(AppIcons.Bell, IosColors.red) },
            ) { Chevron() }
        }
        TonalPillButton(
            if (checking) stringResource(R.string.checking) else stringResource(R.string.check_updates),
            { checkUpdates() },
            Modifier.fillMaxWidth(),
            enabled = !checking,
        )
        release?.takeIf { UpdateManager.isNewer(it.version) && it.apkUrl != null }?.let { available ->
            val progress = downloadProgress
            val downloadActive = progress?.status in setOf(
                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_RUNNING,
                DownloadManager.STATUS_PAUSED,
            )
            PrimaryPillButton(
                stringResource(R.string.download_install),
                {
                    downloadId = UpdateManager.download(context, available)
                    downloadProgress = null
                    status = context.getString(R.string.update_downloading, available.version)
                },
                Modifier.fillMaxWidth(),
                enabled = !downloadActive,
            )
            progress?.let { current ->
                when (current.status) {
                    DownloadManager.STATUS_RUNNING -> {
                        MeterBar(current.fraction ?: 0f, MaterialTheme.colorScheme.primary)
                        NoteBox(
                            current.fraction?.let { context.getString(R.string.download_progress, (it * 100).toInt()) }
                                ?: context.getString(R.string.download_progress_unknown, Formatter.formatFileSize(context, current.downloadedBytes)),
                            StatusTone.ACCENT,
                        )
                    }
                    DownloadManager.STATUS_PENDING -> NoteBox(stringResource(R.string.download_waiting), StatusTone.NEUTRAL)
                    DownloadManager.STATUS_PAUSED -> NoteBox(stringResource(R.string.download_paused), StatusTone.WARNING)
                    DownloadManager.STATUS_SUCCESSFUL -> NoteBox(stringResource(R.string.download_complete), StatusTone.SUCCESS)
                    DownloadManager.STATUS_FAILED -> NoteBox(stringResource(R.string.download_failed, current.reason), StatusTone.DANGER)
                }
            }
        }

        GroupLabel(stringResource(R.string.credits))
        GroupCard {
            ListRow(
                "Pixel IMS / pixel-volte-patch",
                subtitle = stringResource(R.string.upstream_credit),
                onClick = { open(UPSTREAM_PROJECT) },
            ) { Chevron() }
            IconRowDivider()
            ListRow(
                "Tensor cfg.db research",
                subtitle = stringResource(R.string.modem_patch_credit),
                onClick = { open(MODEM_PATCH_REFERENCE) },
            ) { Chevron() }
            IconRowDivider()
            ListRow(
                stringResource(R.string.license),
                subtitle = "GNU General Public License v3.0 · Icons: Lucide (ISC)",
                onClick = { open(GPL) },
            ) { Chevron() }
        }
        Text(
            stringResource(R.string.unofficial_notice),
            style = IosType.Footnote,
            color = IosColors.secondaryLabel,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        PageEnd()
    }
    if (showCurrentChangelog) {
        currentChangelog?.let { WhatsNewDialog(changelog = it, onDismiss = { showCurrentChangelog = false }) }
    }
}
