package dev.bluehouse.enablevolte

enum class ChangelogTone {
    FEATURE,
    IMPROVEMENT,
    FIX,
    IMPORTANT,
}

data class ChangelogItem(
    val title: String,
    val detail: String,
    val tone: ChangelogTone,
)

data class InstalledChangelog(
    val version: String,
    val items: List<ChangelogItem>,
)

object ReleaseChangelogCatalog {
    fun forVersion(version: String): InstalledChangelog? =
        when (version.removePrefix("v")) {
            "2.4.4" ->
                InstalledChangelog(
                    version = "2.4.4",
                    items = listOf(
                        ChangelogItem(
                            title = "The VoLTE icon stays",
                            detail = "The VoLTE and VoWiFi icons stay in the status bar after you swipe the app away. They now work without root too, with a small ongoing notification. The app asks once for unrestricted battery use.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Stronger Fix 5G, with Wi-Fi calling",
                            detail = "Fix 5G now also turns on Wi-Fi calling, allows LTE and 5G if one of them was off, and lets the modem add 5G next to LTE. Calls keep preferring the mobile network, and Wi-Fi calling connects only if your carrier offers it.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Both patches on every Tensor Pixel",
                            detail = "Install both patches works from Pixel 6 to Pixel 10. The app adds what your phone uses and says when a part is not needed. It also tells you when a patch was made for an older system version. Root is still needed.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Live network, repaired",
                            detail = "Home shows your connection live. The Network page updates faster, no longer shows old values as live, and reads the carriers in use without root where Android allows it.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Buy Me A Coffee!",
                            detail = "A new tab with the bank account, one-tap copy and the LankaQR code. The vote is gone.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Merry Christmas and Happy New Year 2027",
                            detail = "A festive look until 7 January. You can switch it off in About.",
                            tone = ChangelogTone.FEATURE,
                        ),
                    ),
                )
            "2.4.3" ->
                InstalledChangelog(
                    version = "2.4.3",
                    items = listOf(
                        ChangelogItem(
                            title = "Corrected: 5G in Sri Lanka needs root",
                            detail = "The app said that a Pixel 6 to 8 does not need root for 5G. With a Sri Lankan SIM every Pixel does. Fix 5G now says what your phone needs. VoLTE and LTE+ still work without root.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "WhatsApp channel",
                            detail = "Tap the WhatsApp icon on Home, or open About, for updates and news about the app.",
                            tone = ChangelogTone.FEATURE,
                        ),
                    ),
                )
            "2.4.2" ->
                InstalledChangelog(
                    version = "2.4.2",
                    items = listOf(
                        ChangelogItem(
                            title = "Built-in access connects reliably",
                            detail = "Setup could stay on Connecting forever, and the app could miss Wireless debugging after it was switched off and on. Both are fixed.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Connects by itself up to Android 17",
                            detail = "The app now really switches Wireless debugging on when it needs it, for example after a restart, and off again when it is done in the background. On Android 18 only you can do that.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Your vote on the future of the app",
                            detail = "Should Pixel IMS 5G become a paid app from 2.5.0? Vote on Home or in About. Nothing is sent unless you vote.",
                            tone = ChangelogTone.IMPORTANT,
                        ),
                    ),
                )
            "2.4.1" ->
                InstalledChangelog(
                    version = "2.4.1",
                    items = listOf(
                        ChangelogItem(
                            title = "Your vote on the future of the app",
                            detail = "Should Pixel IMS 5G become a paid app from 2.5.0, to keep it working on new Android versions and bring it to Google Play? Vote on Home or in About. Nothing is sent unless you vote.",
                            tone = ChangelogTone.IMPORTANT,
                        ),
                    ),
                )
            "2.4.0" ->
                InstalledChangelog(
                    version = "2.4.0",
                    items = listOf(
                        ChangelogItem(
                            title = "Built-in access: no root, no Shizuku app",
                            detail = "Pair the app once with your phone's own Wireless debugging and it has the access it needs. Choose it under About > Change access mode. Root and the Shizuku app still work as before.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "VoLTE stays on after a restart",
                            detail = "Without root, VoLTE used to switch off at every restart. It is now kept on by the phone itself. Turn VoLTE off and on once, or run Fix 5G again, to switch to this.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Android 18 Beta 1",
                            detail = "Tested on a Pixel 7 Pro. Android 18 lets only you turn on Wireless debugging, so after a restart the app asks you to when you want to change something. VoLTE does not need it.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Clear help when Shizuku does not connect",
                            detail = "The app asks for access whenever Shizuku connects and says what is wrong instead of No active SIM. Official Shizuku 13.6 shows an empty app list on Android 17; the app explains this and links a version that works.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Fix 5G tells you if calling works",
                            detail = "It now reports whether your network registered the SIM for calling, not only that the setting is on.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                    ),
                )
            "2.3.2" ->
                InstalledChangelog(
                    version = "2.3.2",
                    items = listOf(
                        ChangelogItem(
                            title = "Root & 5G guide in the app",
                            detail = "The Pixel IMS 5G guide (firmware finder, rooting with Magisk or KernelSU Next, Play Integrity and 5G setup) opens from Home, About and the Fix 5G card when your phone needs root.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Built by Nadeeja Nirmala",
                            detail = "The main tabs carry the Pixel IMS 5G name with the Built by Nadeeja Nirmala signature again, and About opens with the NN logo.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "New icons and a cleaner About page",
                            detail = "Line icons across the app, matching the guide, and an About page rebuilt in the Clear Glass style with website, GitHub, Facebook and LinkedIn links.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Fixes",
                            detail = "The first tab is labelled Home to match its page, and About's download, bug report and notification rows have their own icons instead of a gear.",
                            tone = ChangelogTone.FIX,
                        ),
                    ),
                )
            "2.3.1" ->
                InstalledChangelog(
                    version = "2.3.1",
                    items = listOf(
                        ChangelogItem(
                            title = "Fix 5G explains what Shizuku can do",
                            detail = "Without root, Fix 5G still turns on VoLTE, VoNR, the LTE+ icon, LTE+ and 5G. The card now says, for your phone and SIM, whether 5G also needs root. With a Sri Lankan SIM it does: for the carrier database patch on every Pixel, and also for the 5G band patch on a Pixel 9 or 10.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Ready for Android 18",
                            detail = "Hidden system calls that changed in Android 15 to 17 now fall back safely if Android 18 changes them again, instead of crashing. Tested on Android 17; Android 18 Beta 1 is not yet tested.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Hidden-API access requested once",
                            detail = "The app no longer asks Android for hidden-API access several times per launch, which Android 17 warns a future release will reject.",
                            tone = ChangelogTone.FIX,
                        ),
                    ),
                )
            "2.3" ->
                InstalledChangelog(
                    version = "2.3",
                    items = listOf(
                        ChangelogItem(
                            title = "Fix 5G on this device",
                            detail = "One button on Home first checks whether this phone tells the tower it has 5G bands, then turns on VoLTE, VoNR, the LTE+ icon, LTE+ and 5G NSA + SA and installs only the modem patches this phone needs.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Pixel 10 Pro XL 5G fixed",
                            detail = "The Pixel 10 hid its 5G bands from Sri Lankan networks because the modem's capability table had no entry for them. The new 5G band patch adds the country to a 5G profile. Field-tested on Dialog n78: 5G NSA with B1 + B3 + B41 + n78, up to 535 Mbps.",
                            tone = ChangelogTone.IMPORTANT,
                        ),
                        ChangelogItem(
                            title = "Manual patches",
                            detail = "Install the original carrier database fix, the new 5G band patch, or both, and remove either one. Both are systemless and need a reboot.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Clear Glass design",
                            detail = "A new iOS-style look across the app: Inter type, system colours, inset grouped lists and native-feeling controls.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Pixel 10 one-button field run",
                            detail = "Field Test can run a 5-minute 5G test on a Pixel 10 with modem logs, speed tests and signal samples, saved to one ZIP.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Thank you, and fund this project",
                            detail = "Special thanks to Sanjana Perera of S & R Technologies and Cellular for lending his Pixel 10 Pro XL. A Fund this project section with LankaQR is in About.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                    ),
                )
            "2.2.9" ->
                InstalledChangelog(
                    version = "2.2.9",
                    items = listOf(
                        ChangelogItem(
                            title = "Clearer radio log summary",
                            detail = "The 5G and EN-DC timeline now lists only real changes: NR advertised and EN-DC available per SIM with the serving channel, 5G state transitions and status-bar 5G changes. Ordinary registration lines no longer appear as false events.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Last boot and capability log timing",
                            detail = "The capture shows when the phone last booted and marks each modem capability log as at, since or before the last boot, so a capability written during startup is easy to spot.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Pixel 10 Pro XL 5G is still under investigation",
                            detail = "This release improves the diagnostic capture; it does not fix the Pixel 10 Pro XL staying on LTE where other phones get 5G.",
                            tone = ChangelogTone.IMPORTANT,
                        ),
                    ),
                )
            "2.2.8" ->
                InstalledChangelog(
                    version = "2.2.8",
                    items = listOf(
                        ChangelogItem(
                            title = "Radio log capture in Field Test",
                            detail = "A new root-only option saves the vendor RIL logs (sit-ril), the modem's capability logs, the radio log buffer and telephony state to a ZIP in Downloads, with a Share button. It is read-only and never changes a setting.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "See why 5G was not added",
                            detail = "The capture shows the modem's EN-DC capability events with their cause codes and decodes each capability log into the LTE and 5G band combinations the phone offered the network.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Identifiers redacted by default",
                            detail = "IMSI, ICCID, IMEI, phone numbers and IP addresses are masked before anything leaves the app. Binary RIL files that cannot be redacted are skipped while redaction is on.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Pixel 10 Pro XL 5G is still under investigation",
                            detail = "This release adds the tool to diagnose it; it does not fix the Pixel 10 Pro XL staying on LTE where other phones get 5G.",
                            tone = ChangelogTone.IMPORTANT,
                        ),
                    ),
                )
            "2.2.7" ->
                InstalledChangelog(
                    version = "2.2.7",
                    items = listOf(
                        ChangelogItem(
                            title = "Liquid Glass redesign",
                            detail = "A completely new Home and Network design with translucent glass panels, clear typography and plain-language explanations, in light and dark.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "Live carrier aggregation, in plain sight",
                            detail = "Network shows every current LTE CA carrier with its own band, channel, PCI, bandwidth and signal readings. Totals follow the carriers reported in each sample, so 3 to 2 to 1 carriers update immediately; Android's retained summary is labelled separately.",
                            tone = ChangelogTone.FEATURE,
                        ),
                        ChangelogItem(
                            title = "5G anchor and NR status that tells the truth",
                            detail = "Separates the LTE anchor, an active 5G carrier and nearby cells. When the network advertises 5G but the modem reports EN-DC unavailable, the monitor says 5G advertised, LTE only, instead of implying a 5G connection.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Clean carrier names",
                            detail = "Fixes the raw Android service-state text and the numeric 413-02 title; carriers show as Dialog, SLT-MOBITEL and so on.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Home focused on setup",
                            detail = "Home now holds access, enabled settings and modem compatibility. Live connection, signal and CA readings live on Network.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "More Tensor Pixels for the modem patch",
                            detail = "Adds Pixel 8a, Pixel 9a, Pixel 10 and Pixel 10a to the validated device list. The installer still validates each phone's own modem database first.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Pixel 10 Pro XL 5G is still under investigation",
                            detail = "The modem patch is active and the phone advertises n78 capability, but some Pixel 10 Pro XL users still stay on LTE where other phones get 5G. This release does not fix that yet.",
                            tone = ChangelogTone.IMPORTANT,
                        ),
                    ),
                )
            "2.2.6" ->
                InstalledChangelog(
                    version = "2.2.6",
                    items = listOf(
                        ChangelogItem(
                            title = "KernelSU and Magisk root compatibility",
                            detail = "Includes the working 2.2.5 root startup, queued permission requests and Binder identity fixes. KernelSU mounts only cfg.db at boot without a metamodule; Magisk keeps its existing module path.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Verified mount and firmware revalidation",
                            detail = "Preserves read-only single-file mounting, hash and SELinux checks, rollback on failure, and clear active or stale patch status after firmware updates.",
                            tone = ChangelogTone.IMPROVEMENT,
                        ),
                        ChangelogItem(
                            title = "Accurate field-test callback status",
                            detail = "Includes the 2.2.1 fix distinguishing failed callback registration from successful registration with no events. Timed polling remains the primary evidence when callbacks are unavailable.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Precise field-test evidence warnings",
                            detail = "Includes the 2.2.1 fix separating missing serving cells, conflicting CellInfo and unmatched device-global physical channels, without treating another SIM's evidence as selected-SIM proof.",
                            tone = ChangelogTone.FIX,
                        ),
                    ),
                )
            "2.2.5" ->
                InstalledChangelog(
                    version = "2.2.5",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "KernelSU works without a metamodule",
                                detail = "The regional modem patch now mounts only cfg.db at boot through KernelSU's native module support. No directory overlay or mounting metamodule is required.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Verified read-only single-file mount",
                                detail = "The boot script verifies the source and target, remounts the bind read-only, records its status, and rolls back instead of leaving a partial mount when validation fails.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Clearer patch state after firmware updates",
                                detail = "Setup now distinguishes an active patch from a staged or stale module and offers Revalidate when the modem database must be rebuilt for the current firmware.",
                                tone = ChangelogTone.FIX,
                            ),
                        ),
                )
            "2.2.1" ->
                InstalledChangelog(
                    version = "2.2.1",
                    items = listOf(
                        ChangelogItem(
                            title = "Accurate field-test callback status",
                            detail = "A failed callback registration is no longer described as successful. Timed polling remains the primary evidence when callbacks are unavailable.",
                            tone = ChangelogTone.FIX,
                        ),
                        ChangelogItem(
                            title = "Clearer evidence warnings",
                            detail = "Reports distinguish missing serving-cell observations, conflicting CellInfo, and unmatched device-global physical channels. An unrelated physical-channel snapshot no longer implies a CellInfo conflict.",
                            tone = ChangelogTone.FIX,
                        ),
                    ),
                )
            "2.2.0" ->
                InstalledChangelog(
                    version = "2.2.0",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "Liquid glass, light and dark",
                                detail = "Panels are now translucent glass over a lit background, with a specular rim and highlight. The floating tab bar has a glass lens that slides between tabs. A new button in the top bar switches between System, Light and Dark.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "The modem patch leads Home for root users",
                                detail = "As soon as root is granted, the 5G regional modem patch is the first card on Setup, with its prerequisites checked and one install button. Once active it shrinks to a single line.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "KernelSU and APatch",
                                detail = "The regional modem patch now installs with KernelSU (with a mounting metamodule such as mountify) and APatch, not only Magisk.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Reapply after reboot (Shizuku)",
                                detail = "An opt-in switch on SIM Config saves your changes and reapplies them once Shizuku is running after a reboot.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "No more crash when applying a setting on Android 17",
                                detail = "Android 17 QPR2 changed a system call the app made after every change, which crashed the app even though the setting had applied. That call is now handled safely.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Settings no longer report 'did not accept' by mistake",
                                detail = "The app checked the result before Android had finished applying it. It now waits for the change to land.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Modem patch installs on Android 15 builds that refused it",
                                detail = "The installer failed with 'Unable to find app for caller' when opening the modem database as root. Failures are now shown on the card instead of doing nothing.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "NSA 5G counts as connected",
                                detail = "Setup no longer reports 5G as failing while the phone is on NSA 5G.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "The modem patch always asks first",
                                detail = "Every install, from any screen, now goes through the confirmation dialog.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            "2.1.0" ->
                InstalledChangelog(
                    version = "2.1.0",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "The app opens on the answer",
                                detail = "A new Setup screen tells you whether 5G is working on this SIM and, if it is not, which single thing is blocking it. No more hunting through twenty switches to find the one that matters.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "One-tap fixes",
                                detail = "Each failing check carries the action that addresses it: enable VoLTE, set NR to NSA and SA, enable VoNR, apply the Magisk modem patch, restart IMS, or open band selection.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Checks run in order",
                                detail = "There is no point telling you the modem refused EN-DC if VoLTE was never switched on. The last two checks are outcomes rather than settings — whether an NR cell is actually registered, and whether IMS registered.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "The panels are visible now",
                                detail = "2.0 shipped the glass panels far too faint to see. The design was ported from a web prototype that had a background blur behind every panel, which Android cannot do — so the panels now carry the contrast themselves.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Nothing was removed",
                                detail = "Every individual carrier config switch is one tap away under Expert settings, and the previous overview screen is still there.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            "2.0.0" ->
                InstalledChangelog(
                    version = "2.0.0",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "Live network monitor",
                                detail = "A new Network tab samples the radio every three seconds instead of taking one reading when you open a page. Serving cell, LTE anchor on NSA, and every neighbour cell in view, sorted by strength.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Signal history",
                                detail = "A rolling plot of the last ninety samples with min, mean and max. A dropout has a shape - a cliff is a handover, a slow slide is you walking away from the cell.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Cell log",
                                detail = "Handovers, band changes, NR leg up and down, service loss and sudden signal drops, each timestamped. Only real transitions are recorded, not every sample.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Full parameter grid",
                                detail = "PCI, EARFCN and NR-ARFCN, TAC, cell ID, RSRQ, SINR, CSI-RSRP, CSI-SINR, RSSI, CQI, bandwidth and timing advance, all on one screen.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Rebuilt interface",
                                detail = "A new design: a lit navy ground with frosted panels, an animated swept-arc gauge for the headline reading, and Chakra Petch and JetBrains Mono shipping with the app so measurements are set in a real fixed-width face.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Nothing was removed",
                                detail = "The attach trace, physical channels, registry event log and CarrierConfig diff are all still there, now one tap away under Deep diagnostics on the Network tab.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            "1.0.9" ->
                InstalledChangelog(
                    version = "1.0.9",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "A completely new look",
                                detail = "The violet and cyan glass theme is gone. The app now uses a neutral instrument palette: grey structure, one blue accent, and colour reserved for signal state so a green reading actually means something.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Readings are monospaced",
                                detail = "Band numbers, NRARFCN, PCI, signal measurements, and the event log now use a fixed-width face, so digits stay in their columns instead of shifting sideways as a live reading updates.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Organised, not cluttered",
                                detail = "Settings rows no longer each float in their own card. Related controls are grouped into panels with dividers, so SIM Config reads as four decisions rather than twenty loose switches.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Navigation bar redesigned",
                                detail = "The floating rounded pill is now a flush bar with a hairline above it, and the bouncing icon animation is gone.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Better light mode",
                                detail = "Signal colours are tuned separately for light and dark instead of sharing one value, so nothing is washed out on a white background.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Pages open faster",
                                detail = "The entrance animation on every page header has been removed. It delayed the first reading by about four tenths of a second each time you opened a page.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                        ),
                )
            "1.0.8" ->
                InstalledChangelog(
                    version = "1.0.8",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "Switches tell the truth",
                                detail = "Every SIM Config switch now waits for the device to confirm the change and reads the value back. A setting the modem refuses reports why instead of quietly showing itself as on.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "No more freezing on toggle",
                                detail = "Applying a setting no longer runs on the interface thread, so the app stays responsive and cannot hang while a root or Shizuku write is in progress.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Settings survive rotation",
                                detail = "Rotating the phone or switching between light and dark no longer discards the SIM Config page or interrupts a change that is still being applied.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Tidier SIM Config page",
                                detail = "Controls are grouped into Network, Calling, and Status bar sections instead of one long list, and each one shows when it is applying.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Faster page load",
                                detail = "The page reads the carrier configuration once rather than around thirty times, and no longer scans every configuration field it never used.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Please re-check your settings",
                                detail = "Every SIM Config control was rewritten in this release. Open SIM Config once after updating and confirm your VoLTE, VoNR, and band choices still read correctly.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            "1.0.7" ->
                InstalledChangelog(
                    version = "1.0.7",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "Much smaller download",
                                detail = "Code shrinking is now enabled and fourteen unused libraries have been removed, cutting the release package from about 54 MB to roughly 3 MB.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "No feature changes",
                                detail = "This release is internal housekeeping only. Root and Shizuku behaviour, band selection, the modem patch, and field test are all unchanged.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                            ChangelogItem(
                                title = "Automated build checks",
                                detail = "Every change is now compiled and unit tested automatically before release, so build regressions are caught earlier.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                        ),
                )
            "1.0.6" ->
                InstalledChangelog(
                    version = "1.0.6",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "Small bug fixes",
                                detail = "Root SIM Config choices now stay together instead of later VoNR, VoWiFi, or enhanced-data-icon changes replacing earlier choices.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Persistent Root profiles",
                                detail = "The app saves one complete profile per SIM and restores it after reboot, user unlock, app update, or Root service reconnect.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Safe reset behavior",
                                detail = "Restore Google defaults also removes the saved Root profile. Shizuku controls remain session-only and may reset after reboot.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            "1.0.5" ->
                InstalledChangelog(
                    version = "1.0.5",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "VoLTE Fix",
                                detail = "Root mode can now show a live boxed VoLTE badge in Android’s right-side status area while IMS is registered over LTE or NR. The icon disappears when cellular IMS disconnects.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Live VoWiFi indicator",
                                detail = "A separate right-side VoWiFi icon appears only when IMS is genuinely registered through IWLAN. These indicators do not create an ongoing notification.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Root VoWiFi repair",
                                detail = "A reversible per-SIM repair opens the Android WFC gates, selects Wi-Fi preferred, restarts IMS, and reports carrier ePDG, profile, DNS, or authentication blockers honestly.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Deeper IMS reports",
                                detail = "Field reports now include the effective VoWiFi setting, IMS registration transport, IWLAN state, Wi-Fi state, and sanitized recent failure evidence.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Small update",
                                detail = "This release focuses on VoLTE and VoWiFi visibility and diagnostics. It does not change the regional 5G modem patch or bypass carrier IMS provisioning.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            "1.0.4r" ->
                InstalledChangelog(
                    version = "1.0.4 rev",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "How to enable 5G",
                                detail = "The in-app guide now starts with dedicated, step-by-step Root and Shizuku 5G setup paths using the exact controls users need.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Root setup made explicit",
                                detail = "The guide covers Root Force, the Magisk regional modem compatibility patch, the required reboot, NSA-first testing, and firmware-update recovery.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Clear Shizuku workflow",
                                detail = "Shizuku users get a separate Automatic-bands, Force NSA, Easy Mode, regional-profile, Monitor, and Field Test sequence.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Regional limit remains honest",
                                detail = "Shizuku can open Android-side gates but cannot replace Tensor cfg.db. A modem-policy rejection can still require the Root/Magisk patch.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            "1.0.4" ->
                InstalledChangelog(
                    version = "1.0.4",
                    items =
                        listOf(
                            ChangelogItem(
                                title = "Beautiful post-update changelogs",
                                detail = "OTA updates now open a versioned liquid-glass What’s New screen. It preserves GitHub release notes across Android’s installer and can be reopened from About.",
                                tone = ChangelogTone.FEATURE,
                            ),
                            ChangelogItem(
                                title = "Premium interface redesign",
                                detail = "A calmer hierarchy, semantic status colors, refined typography, compact expert controls, glass surfaces and restrained motion now scale cleanly across Pixel displays.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Perfectly aligned navigation",
                                detail = "The bottom bar is now custom-built with equal cells, fixed centered icon slots and stable label baselines. The app header also carries the by Nirmala signature.",
                                tone = ChangelogTone.FIX,
                            ),
                            ChangelogItem(
                                title = "Safer mobile-only diagnostics",
                                detail = "Monitor and Field Test temporarily disable Wi-Fi, fail closed if isolation cannot be confirmed, and restore the previous Wi-Fi state when the session ends.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                            ChangelogItem(
                                title = "Deeper field reports",
                                detail = "Reports now identify the OS build, operational PLMN, evidence source, NR and EN-DC flag semantics, IMS/callback coverage, readable policy gates and sanitized root modem deltas.",
                                tone = ChangelogTone.IMPROVEMENT,
                            ),
                            ChangelogItem(
                                title = "Honest Shizuku guidance",
                                detail = "Every Pixel using Shizuku receives the regional 5G limitation notice on stock Pixel OS and supported alternative Pixel operating systems.",
                                tone = ChangelogTone.IMPORTANT,
                            ),
                        ),
                )
            else -> null
        }

    fun fromReleaseNotes(
        version: String,
        notes: String,
    ): InstalledChangelog? {
        val items =
            notes
                .lineSequence()
                .map(String::trim)
                .filter { it.startsWith("- ") || it.startsWith("* ") }
                .map { it.drop(2).trim() }
                .filter(String::isNotBlank)
                .map { line ->
                    val titleMatch = Regex("^\\*\\*(.+?)\\*\\*[:—-]?\\s*(.*)$").find(line)
                    val title = titleMatch?.groupValues?.get(1)?.trim()?.trimEnd(':', '—', '-')
                        ?: line.substringBefore(":").trim().take(72)
                    val detail = titleMatch?.groupValues?.get(2)?.trim().orEmpty()
                        .ifBlank {
                            line.substringAfter(":", missingDelimiterValue = line).trim()
                        }
                    ChangelogItem(
                        title = title,
                        detail = detail.takeIf { it != title }.orEmpty(),
                        tone = toneFor("$title $detail"),
                    )
                }
                .take(10)
                .toList()
        return items.takeIf(List<*>::isNotEmpty)?.let {
            InstalledChangelog(version.removePrefix("v"), it)
        }
    }

    private fun toneFor(value: String): ChangelogTone {
        val normalized = value.lowercase()
        return when {
            listOf("warning", "important", "root", "shizuku", "safety").any(normalized::contains) ->
                ChangelogTone.IMPORTANT
            listOf("fix", "crash", "restore", "correct").any(normalized::contains) ->
                ChangelogTone.FIX
            listOf("improve", "redesign", "refine", "report").any(normalized::contains) ->
                ChangelogTone.IMPROVEMENT
            else -> ChangelogTone.FEATURE
        }
    }
}
