# Changelog

### 2.4.4 - VoLTE icon that stays, live network, Buy Me A Coffee

- **The VoLTE and VoWiFi icons survive closing the app.** With root, the service that draws them now runs apart from the app. Without root a small foreground service keeps them up to date through Shizuku or built-in access; it is off until the user agrees. Built-in access keeps Wireless debugging on while the icons are on.
- The app asks once for unrestricted battery use, and About shows whether it is on.
- **Fix 5G** also turns on Wi-Fi calling (preferring the mobile network, so VoLTE still registers on Wi-Fi where the carrier has none), adds LTE and 5G to the allowed network types when one is missing, and enables EN-DC where the modem has a switch for it. Undo restores the network types and the Wi-Fi calling switch.
- **Install both patches** is available on every supported Tensor Pixel. The 5G band patch is skipped, with an explanation, on phones whose modem has no band table.
- Patches record the system version they were made for, and the app says when an update has made them outdated.
- **Live network:** old values are cleared when a reading fails, the message names the access that is missing, and readings come every 2 seconds. The carriers in use can be read without root where Android allows it. Home shows the live connection.
- Access: a root service that does not answer no longer leaves the app on "Connecting"; a restarted phone process no longer needs an app restart; quick-settings tiles work with root; every SIM gets its saved settings back even if another one fails.
- Android 18 Beta 2: a second way to reach hidden system calls, a memory-light background service, and advice to use built-in access where Shizuku does not start. Not tested on a Beta 2 phone yet.
- **Buy Me A Coffee!** tab with the bank account, one-tap copy of the number and the LankaQR code; Donate button on Home. The vote is removed.
- Christmas and New Year 2027 look until 7 January, and a New Year notification at midnight local time.
- See the [release notes](.github/release-notes/v2.4.4.md).

### 2.4.3 - Corrected 5G guidance, WhatsApp channel

- **Corrected 5G guidance without root.** Fix 5G told unrooted Pixel 6 to 8 users that root is not needed for 5G. With a Sri Lankan SIM (MCC 413) every Pixel needs root for 5G: Pixel 6, 7 and 8 for the carrier database (`cfg.db`) patch, Pixel 9 and 10 for that patch and the 5G band patch. VoLTE and LTE+ still work without root.
- For other countries the app now says that root may be needed, instead of saying that the settings are enough.
- The root & 5G guide button is shown to every unrooted user on the Fix 5G card. This corrects the 2.3.1 entry below.
- The WhatsApp icon on Home and a row in About open the app's WhatsApp channel.
- See the [release notes](.github/release-notes/v2.4.3.md).

### 2.4.2 - Built-in access connects reliably

- Setup could stay on "Connecting…" forever: the ADB library sometimes misses the end of a command's output. The app now waits for its helper instead, with a time limit.
- Wireless debugging gets a new port each time it is switched on, and the local network can still announce the old one. The app now keeps looking until a port answers.
- Up to Android 17 the app switches Wireless debugging on by itself again. It took the mere existence of `MANAGE_DEBUGGING` for Android 18's restriction; now it goes by whether the system refuses.
- After restoring settings in the background, the app switches Wireless debugging off again if it had switched it on.
- See the [release notes](.github/release-notes/v2.4.2.md).

### 2.4.1 - Vote on the future of the app

- Home and About ask whether the app should become paid (a one-time $2.99) from 2.5.0. Nothing is sent before the user taps an answer. A vote contains the answer, phone model, Android version, app version and a random number; the service is in [`server/vote`](server/vote).
- See the [release notes](.github/release-notes/v2.4.1.md).

### 2.4.0 - Built-in access, VoLTE that survives a restart, Android 18 Beta 1

- **Built-in access:** the app pairs once with the phone's own Wireless debugging and starts its own helper with ADB shell rights, so unrooted users need no other app. The helper only forwards this app's binder calls and cannot run commands. Root and the Shizuku app remain available.
- **VoLTE stays on after a restart without root.** Since the March 2026 Pixel firmware, carrier-config overrides are accepted only as temporary. The app now also sets the VoIMS opt-in and the 4G calling switch in the subscription database, which Android honours before the carrier config. Turning VoLTE off clears the opt-in.
- "Reapply after reboot" is on by default and also runs when the app is opened.
- The app requests Shizuku access whenever Shizuku connects, not only at launch, and shows the actual problem with a button that solves it. It explains that official Shizuku 13.6 lists no apps on Android 17 ([Shizuku issue 1988](https://github.com/RikkaApps/Shizuku/issues/1988)).
- Android 18 Beta 1: switching Wireless debugging on is reserved for system apps (`MANAGE_DEBUGGING`), so the app asks the user and sends a reminder after a restart.
- Fix 5G reports whether the network registered the SIM for calling. The VoLTE tile waits for its change before restarting IMS. SIM Config says why its controls are missing instead of hiding them.
- See the [release notes](.github/release-notes/v2.4.0.md).

### 2.3.2 - Root & 5G guide, Built by Nadeeja Nirmala, new icons

- The [Pixel IMS 5G guide](https://barrylk.github.io/pixel-ims-5g-guide/) (firmware finder, Magisk / KernelSU Next rooting, Play Integrity, 5G setup) opens from Home, About and the Fix 5G card when the phone needs root.
- The main tabs show "Pixel IMS 5G · Built by Nadeeja Nirmala" with the NN mark; About opens with the NN logo, drawn as a vector so it reads in light and dark.
- Lucide line icons (ISC) across the app, matching the guide; About rebuilt in the Clear Glass style with website, GitHub, Facebook and LinkedIn links.
- Fixes: the first tab is labelled Home to match its page; About's download, bug-report and notification rows no longer all use the gear icon.
- See the [release notes](.github/release-notes/v2.3.2.md).

### 2.3.1 - Shizuku guidance for Fix 5G, Android 18 groundwork

- Fix 5G tells Shizuku users what their phone needs: Pixel 6 to 8 are covered by the carrier settings; a Pixel 10 in Sri Lanka needs root for the 5G band patch; Pixel 9 / 10 elsewhere need root to check. Shizuku cannot read or mount modem files (verified on a Pixel 7 Pro, Android 17, as uid 2000 / `u:r:shell:s0`).
- Hidden telephony calls (SIM lookups, network-type mask, carrier config read and root write) fall back to a name-and-type match if Android 18 changes their signatures, instead of crashing.
- Hidden-API access is requested once per process (Android 17 warned that repeat requests will be rejected).
- See the [release notes](.github/release-notes/v2.3.1.md).

### 2.3 - Fix 5G, Pixel 10 Pro XL 5G fixed, Clear Glass

- New **Fix 5G on this device** button on Home: checks whether the phone tells the tower its 5G bands, then turns on VoLTE, VoNR, the LTE+ icon, LTE+ and 5G NSA + SA and installs only the modem patches the phone needs.
- **Pixel 10 Pro XL 5G fixed.** The modem's network-to-capability table (`ap_plmn_mapping.binarypb`) had no entry for Sri Lanka, so the default profile reported no EN-DC band combinations. The new 5G band patch (`pixelims5g_uecap`) adds the country to the `IN_GEN` profile. Field-tested on Dialog n78: 5G NSA on B1 + B3 + B41 + n78, up to 535 Mbps down.
- Manual patches: install the original carrier database fix, the 5G band patch, or both, and remove either.
- Clear Glass redesign across the app.
- Pixel 10 one-button 5G field run with modem DM logs, speed tests and signal samples.
- Special thanks to Sanjana Perera (S & R Technologies and Cellular) and a new Fund this project section.
- See the [release notes](.github/release-notes/v2.3.md).

### 2.2.10 - KernelSU late-load support

- The regional modem patch now works with KernelSU late-load (temporary root) instead of refusing it ([#23](https://github.com/barrylk/Pixel-IMS-5G/issues/23)). The same verified single-file bind runs, and the app explains that the modem read the stock database at boot and that temporary root must be reapplied after each reboot.
- The radio log summary no longer calls a capability log without band combinations an empty capability; it is a feature/bandwidth table.
- The Pixel 10 Pro XL 5G issue remains open.
- See the [release notes](.github/release-notes/v2.2.10.md).

### 2.2.9 - clearer radio log summary

- Fixes the radio log summary's EN-DC list, which in 2.2.8 matched ordinary registration lines that merely print `isEnDcAvailable`.
- New 5G / EN-DC timeline with changes only: NR advertised and EN-DC available per SIM with the serving channel, NetworkTypeController transitions, status-bar 5G changes, RIL EN-DC capability lines and SCG failures. Bursts of duplicate reports collapse to where they settled.
- Shows the last boot time and marks each modem capability log as at, since or before the last boot.
- The Pixel 10 Pro XL 5G issue remains open.
- See the [release notes](.github/release-notes/v2.2.9.md).

### 2.2.8 - radio log capture

- New root-only **Radio log capture** in Field Test: saves the vendor RIL logs (sit-ril), the modem's UE-capability logs, extended radio logs, the radio log buffer and telephony state to a ZIP in Downloads, with a Share button. Read-only; nothing is enabled or changed.
- Shows the modem's EN-DC capability events with cause codes and decodes each capability log into the LTE + 5G combinations the phone offered the network.
- Identifiers (IMSI, ICCID, IMEI, phone numbers, IP addresses) are redacted by default; binary RIL files that cannot be redacted are skipped while redaction is on.
- The Pixel 10 Pro XL 5G issue remains open; this release adds the tool to diagnose it.
- See the [release notes](.github/release-notes/v2.2.8.md).

### 2.2.7 Liquid - redesigned app and detailed live monitor

- Liquid Glass redesign of Home and Network, in light and dark, with plain-language explanations.
- Network shows every current LTE CA carrier with its band, channel, PCI, bandwidth and signal readings; totals follow each sample and Android's retained summary is labelled separately.
- Separates the LTE anchor, active 5G carrier and nearby cells; reports "5G advertised · LTE only" when the modem says EN-DC is unavailable. Never borrows another SIM's readings.
- Fixes raw service-state text and numeric carrier titles such as `413-02`.
- Home holds setup, access, enabled settings and modem compatibility; live readings moved to Network.
- Adds Pixel 8a, Pixel 9a, Pixel 10 and Pixel 10a to the modem-patch device list. Field-test reports include the hardware SKU.
- Known limitation: some Pixel 10 Pro XL users still stay on LTE where other phones get n78; not fixed in this release.
- See the [release notes](.github/release-notes/v2.2.7.md).

### 2.2.6 - combined root compatibility and field-test fixes

- Combines the working 2.2.5 root build with all diagnostic fixes from the public 2.2.1 release; version code 38 upgrades both build lines.
- Preserves shell-resolved root startup, queued permission requests and Binder identity handling for KernelSU and Magisk.
- KernelSU binds only `cfg.db` at boot without a metamodule, with hash/SELinux checks, a read-only remount and rollback on failure. Magisk and APatch keep their existing installation paths.
- Setup distinguishes active, staged and stale patches and supports firmware revalidation.
- Field-test reports distinguish callback registration failure from no delivered events, and separate missing serving cells, conflicting CellInfo and unmatched device-global physical channels.
- See the [release notes](.github/release-notes/v2.2.6.md) for update signing and revalidation instructions.

### 2.2.0 - liquid glass, the modem patch up front, and issue fixes

- **Liquid glass UI** in light and dark, with an in-app System / Light / Dark switch in the top bar.
- **The 5G regional modem patch leads Setup** as soon as root is granted, with its prerequisites checked and one install button. Every install goes through the confirmation dialog.
- **KernelSU and APatch** can install the modem patch, not only Magisk ([#13](https://github.com/barrylk/Pixel-IMS-5G/issues/13)).
- **Reapply after reboot** for Shizuku mode, opt-in on SIM Config ([#6](https://github.com/barrylk/Pixel-IMS-5G/issues/6)).
- **Fixed:** the app crashing after applying a setting on Android 17 QPR2 ([#7](https://github.com/barrylk/Pixel-IMS-5G/issues/7)), and settings wrongly reported as "did not accept" ([#14](https://github.com/barrylk/Pixel-IMS-5G/issues/14)).
- **Fixed:** the modem patch failing with "Unable to find app for caller" ([#15](https://github.com/barrylk/Pixel-IMS-5G/issues/15)); install errors now show on the card.
- **Fixed:** NSA 5G reported as not connected; root mode passing the access check through a Shizuku grant; pages stuck on "no SIM" when SIMs loaded late; buttons left disabled after rotating mid-action.

### [2.1.0](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v2.1.0) - task-first setup

**The app opens on the question you actually have.** Every version until now opened on a settings list,
which assumes you already know which of twenty switches is holding 5G back.

- **Setup screen.** Runs the checks that have to pass for 5G on this SIM, in dependency order, and names
  the single one that is blocking: privilege, IMS support, VoLTE, NR architecture, band selection, VoNR,
  the Magisk modem region patch, whether an NR cell is actually registered, and whether IMS registered.
- **One-tap fixes.** Each failing check carries its own action - enable VoLTE, set NR to NSA + SA, enable
  VoNR, apply the modem patch, restart IMS, or jump to band selection.
- **Outcomes, not just settings.** The last two checks report what the radio is actually doing, so the
  screen ends with evidence rather than intent.
- **Nothing was removed.** Every individual switch is one tap away under *Expert settings*, and the
  previous overview keeps its own route.

**The panels are visible now.** 2.0's glass was ported from a web prototype where every panel also had
`backdrop-filter: blur()` behind it. Android has no backdrop blur, and the alpha values came across without
it - a 7% white fill over a near-black ground lands about ten levels above the background, which is an
outline, not glass. The fill now carries roughly three times the alpha, the ground is lifted off the void
so panels have something to sit above, and a one-pixel sheen along the top edge stands in for the highlight
the blur used to give.

### [2.0.0](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v2.0.0) - live network monitor, new interface

**Network monitoring.** The app could already read every field a cell monitor shows, but only as a one-shot
snapshot taken when a page happened to open. 2.0 turns that into an actual monitor.

- **Live sampling.** A new Network tab samples the radio every three seconds. Serving cell with the full
  parameter set, the LTE anchor when the phone is on NSA, and every cell in view sorted by strength.
- **Signal history.** A rolling plot of the last ninety RSRP samples with min, mean and max. A dropout has a
  shape, and the shape is the diagnosis.
- **Cell log.** Handover, band change, NR leg up and down, service lost, and drops of 12 dB or more - each
  timestamped. Only real transitions are logged; a log that records every sample is a log nobody reads.
- **Parameter grid.** PCI, EARFCN / NR-ARFCN, TAC, cell ID, RSRQ, SINR, CSI-RSRP, CSI-SINR, RSSI, CQI,
  bandwidth and timing advance.
- **Nothing was removed.** The attach trace, physical channels, TelephonyRegistry log and CarrierConfig diff
  keep their own route, reachable from Network under *Deep diagnostics*.

**Interface.** Rebuilt again, this time with depth.

- A lit navy-teal ground with frosted panels over it. 1.0.9 was flat and neutral; translucency needs something
  to be translucent over, which is what the original glass theme lacked.
- An animated swept-arc gauge for the headline reading, with the quality ramp driving its colour.
- **Chakra Petch** and **JetBrains Mono** now ship with the app, so display type and measurements have real
  faces instead of whatever the device happened to substitute.
- Corner radii return to 18-26dp, and the navigation bar floats again - as frosted glass with a lit edge,
  matching the panels rather than the opaque pill of earlier versions.
- Instrument tokens (panel fill, hairline, the good/fair/poor ramp) live in their own theme layer rather than
  being squeezed into approximate Material roles.

### [1.0.9](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.9) - new interface

- **A completely new look.** The violet/blue/cyan glassmorphism is gone: no gradient backdrop, no
  colour blobs behind the content, no translucent cards. The app now uses a neutral instrument
  palette — grey carries the structure, one blue is the accent, and colour is spent only on signal
  state, so a green reading means something.
- **Readings are monospaced.** Band numbers, physical-channel captures, diagnostic values, the
  TelephonyRegistry event log and root evidence use a fixed-width face, so digits keep their columns
  as a live measurement updates.
- **Organised, not cluttered.** Property rows no longer each draw their own floating card. Related
  controls are grouped into panels with hairline dividers — SIM Config is now Network, Calling,
  Status bar, quick tiles and miscellaneous rather than one undifferentiated scroll.
- **Navigation bar redesigned.** The floating 28dp rounded pill with its shadow and spring-animated
  icons is now a flush bar with a hairline above it, with selection shown by colour alone.
- **Better light mode.** Signal colours are tuned per theme instead of one value serving both, and
  four hard-coded greens that were never in the palette are gone.
- **Pages open faster.** The page-header entrance animation is removed; it delayed the first reading
  by roughly 400 ms on every page open.
- Corner radii top out at 16dp, where the old scale began. Dynamic colour is deliberately not offered:
  the palette carries meaning, and wallpaper-derived hues would decide the signal colours.

### [1.0.8](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.8) - honest SIM Config controls

- **Switches tell the truth.** Every SIM Config control now writes, reads the value back, and only
  then settles. A setting the modem refuses reports why, instead of quietly moving to the position
  you asked for. This is the same class of problem as the `1.0.6` fix, one layer up.
- **No more freezing on toggle.** Privileged writes no longer run on the interface thread. Toggling
  a setting cannot hang the app or trip an ANR while the root or Shizuku call is out.
- **Settings survive rotation.** The page state moved into a `ViewModel`, so rotating the phone or
  switching light/dark no longer throws away the page — or a change still being applied.
- **Tidier page.** Controls are grouped into Network, Calling, and Status bar sections rather than one
  undifferentiated scroll, and each shows an *Applying…* state while its write is in flight.
- **Faster load.** The page reads the carrier configuration once instead of roughly thirty times, and
  the reflection scan over every `CarrierConfigManager` field is gone — its result was never used.
- The privileged operations that pause mid-sequence (easy mode, root force, Google-defaults restore,
  the Shizuku regional patch, Tensor CA, undo) are now `suspend`, so the compiler enforces that they
  stay off the main thread rather than each caller having to remember.
- **Please re-check your settings after updating.** Every SIM Config control was rewritten here. Open
  SIM Config once and confirm your VoLTE, VoNR, and band choices still read correctly.

### [1.0.7](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.7) - internal cleanup

- **Much smaller download.** Code shrinking (R8) and resource shrinking are now enabled, and fourteen unused libraries have been removed. The release package drops from about 54 MB to roughly 3 MB.
- **No feature changes.** Root and Shizuku behaviour, band selection, the regional modem patch, and field test are all unchanged. Nothing about the 5G workflow is different.
- **Automated build checks.** Every push is now compiled, linted, and unit tested on GitHub before a release can be cut.
- One test-only dependency was added so unit tests keep a real `org.json` implementation on the JVM.

### [1.0.6](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.6) - small bug fixes

- Fixed VoNR, VoWiFi, enhanced-data-icon, and other Root SIM controls replacing
  one another when changed separately.
- Root mode now saves one complete CarrierConfig profile per SIM and restores
  it after reboot, user unlock, app update, or Root service reconnect.
- **Restore Google defaults** also clears the saved Root profile.
- Shizuku remains session-only and may reset after reboot, as intended.

### [1.0.5](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.5) — small update

- Added the **VoLTE Fix**: Root mode now displays a compact boxed VoLTE badge
  in Android's right-side status area only while IMS is registered over LTE or
  NR.
- Added a separate live VoWiFi indicator that appears only for real IMS over
  IWLAN. Neither indicator creates an ongoing notification.
- Added a reversible, per-SIM **Root VoWiFi repair** that opens Android WFC
  gates, selects Wi-Fi preferred, restarts IMS, and reads the result back.
- Added actionable VoWiFi diagnostics for missing IMS data profiles, ePDG
  timeouts, DNS failures, and carrier IKE authentication rejection.
- Expanded field reports with the effective VoWiFi setting, IMS transport,
  IWLAN state, Wi-Fi state, and sanitized recent failure evidence.

### [1.0.4 rev](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.4r)

- Added prominent, step-by-step **How to enable 5G** instructions inside the
  app for Root and Shizuku users.
- Documented the complete Root path: Automatic bands, Force NSA, Root Force,
  Magisk regional modem compatibility install, reboot, and field verification.
- Documented the complete Shizuku path: Automatic bands, Force NSA, Easy Mode,
  reversible regional profile, Monitor, and Field Test.
- Clarified that Shizuku opens Android-side gates but cannot replace Tensor
  `cfg.db`; modem-policy rejection may still require the Root/Magisk patch.
- Fixed OTA comparison so `1.0.4r` is recognized as newer than `1.0.4`.

### [1.0.4](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.4)

- Added a versioned liquid-glass **What’s New** experience after OTA updates,
  with semantic colors highlighting features, improvements, fixes, and
  important limitations. The current changelog can be reopened from **About**.
- Persisted the GitHub target version and release notes across Android’s
  installer, with an embedded structured fallback for sideloaded or interrupted
  updates.
- Redesigned the complete interface with premium typography, calmer spacing,
  semantic radio-status colors, refined glass surfaces, and restrained motion.
- Replaced the Material bottom navigation with fixed, perfectly centered icon
  slots and stable labels, and added the **by Nirmala** app signature.
- Added reversible Wi-Fi isolation for Monitor and Field Test, with fail-closed
  behavior and automatic restoration.
- Expanded reports with OS/build identity, operational PLMN, evidence
  provenance, NR/EN-DC semantics, IMS/callback coverage, readable policy gates,
  and sanitized root modem deltas.
- Added an honest regional-5G Shizuku limitation notice for stock Pixel OS and
  alternative Pixel operating systems.

### [1.0.3](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.3)

- Added automatic GitHub release checks at startup and periodically in the
  background.
- Added a polished **New version x.x.x is available** Android notification,
  shown once for each newer release.
- Added an **Update now** notification action that opens the in-app GitHub
  updater directly.
- Added live download percentage and pending, paused, completed, and failed
  states inside the app.
- Added a secure installer handoff after the signed APK finishes downloading,
  including Android's unknown-app-source permission flow when required.
- Preserved the established package name and OTA signing identity, allowing
  existing installations to update without uninstalling.

### [1.0.2r](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.2r)

- Reorganized the app into **Home**, **Controls**, **Monitor**, and
  **Field Test** so IMS/5G and band controls are easier to find.
- Restored the complete IMS, 5G, LTE+, carrier aggregation, radio-profile, and
  LTE/NR band-selection controls in their dedicated sections.
- Added standard and Aggressive 5G field-test modes with detailed evidence
  capture, small connectivity checks, automatic restoration, and sanitized
  report export.
- Prevented Pixel 6 band-page crashes when Android rejects system-selection
  channel readback. Callback-confirmed selection remains usable on supported
  Android 16 and Android 17 builds.
- Made Shizuku Automatic Bands failures non-fatal and clearly report modem or
  Android restrictions instead of closing the complete regional profile.
- Added the in-app **How to use** guide and updated interface screenshots.

### [1.0.1](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.1)

- Added the reversible Shizuku regional compatibility profile for Android 16
  and Android 17.
- Added verification of effective NR modes and network gates instead of
  treating a successful Binder call as proof that the modem accepted a change.
- Added documented Dialog Sri Lanka n78 NSA field results and a real-world
  speed-test example.
- Clarified which Android-side VoLTE, VoWiFi, LTE+, band, and field-test
  functions work with Shizuku and which Tensor modem changes remain root-only.

### [1.0.0](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v1.0.0)

- Promoted the project to its first stable release under
  `com.nirmala.pixel5gims`.
- Expanded the privacy-labelled 5G field-test dump with NR frequency,
  registration, CarrierConfig, callback, cell, IMS, and sanitized privileged
  evidence.
- Added the validated, reversible Magisk Tensor regional modem compatibility
  patch with schema checks, database integrity verification, backup, and
  restoration safeguards.
- Added signed GitHub release APK support for future in-app updates.

> **Upgrade note:** version `0.12.6` changed the application ID to
> `com.nirmala.pixel5gims`, so users of the older package had to uninstall it
> once. Updates from `0.12.6` onward, including `1.0.5`, install normally.
