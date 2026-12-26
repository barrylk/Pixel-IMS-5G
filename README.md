# Pixel IMS 5G

IMS controls, radio configuration and live network diagnostics for Google Tensor Pixel phones, with **built-in access** (no root, no other app), **Root** and **Shizuku** backends.

[**Download 2.4.4**](https://github.com/barrylk/Pixel-IMS-5G/releases/download/v2.4.4/Pixel-IMS-5G-v2.4.4.apk) · [Release notes](https://github.com/barrylk/Pixel-IMS-5G/releases/tag/v2.4.4) · [**Root & 5G guide**](https://barrylk.github.io/pixel-ims-5g-guide/) · [Install and update guide](docs/release-guide.md) · [Changelog](CHANGELOG.md) · [Report an issue](https://github.com/barrylk/Pixel-IMS-5G/issues)

<p align="center">
  <a href="https://github.com/barrylk/Pixel-IMS-5G/blob/main/assets/promo/pixel-ims-5g-v2.3.2-promo-vertical.mp4">
    <img src="assets/promo/v2.3.2-preview.gif" alt="Pixel IMS 5G 2.3.2 promo: Root and 5G guide in the app, Shizuku or root, Pixel 6 to Pixel 10" width="300">
  </a>
  <br>
  <sub><b>2.3.2 video:</b> <a href="https://github.com/barrylk/Pixel-IMS-5G/blob/main/assets/promo/pixel-ims-5g-v2.3.2-promo-vertical.mp4">watch the 2.3.2 video with sound</a> · Earlier: <a href="https://github.com/barrylk/Pixel-IMS-5G/blob/main/assets/promo/pixel-ims-5g-v2.3-promo-vertical.mp4">2.3 promo</a> · <a href="https://github.com/barrylk/Pixel-IMS-5G/blob/main/assets/promo/pixel-ims-5g-promo.mp4">16:9</a> · <a href="https://github.com/barrylk/Pixel-IMS-5G/blob/main/assets/promo/pixel-ims-5g-promo-vertical.mp4">9:16</a></sub>
</p>

## Current release: 2.4.4

**2.4.4** keeps the VoLTE icon in the status bar after the app is closed, with or without root, adds Wi-Fi calling to Fix 5G, offers both patches on every Tensor Pixel, shows the connection live on Home and adds the Buy Me A Coffee! tab. Version code **50**.

**2.4.3** corrected the 5G guidance for phones without root and added the WhatsApp channel.

**2.4.0** gives the app its own access, so unrooted phones no longer need the Shizuku app: pair once with Wireless debugging and you are done. Without root, **VoLTE now stays on after a restart**. Works on Android 18 Beta 1.

**2.3.2** brought the [Root & 5G guide](https://barrylk.github.io/pixel-ims-5g-guide/) into the app, restored the *Built by Nadeeja Nirmala* signature and NN logo, and moved the app to line icons that match the guide.

**2.3.1** told Shizuku users what Fix 5G can do on their phone (the modem patches need root), prepares the app's hidden system calls for Android 18, and requests hidden-API access only once. Below is what 2.3 introduced.

**2.3 fixes 5G on the Pixel 10 Pro XL and adds a one-tap Fix 5G button.** 

| What's new | What it does |
| --- | --- |
| **Fix 5G on this device** | One button on Home. It first checks whether this phone tells the tower it has 5G bands, then turns on VoLTE, VoNR, the LTE+ icon, LTE+ and 5G NSA + SA, and installs only the modem patches this phone needs |
| **Pixel 10 Pro XL 5G fixed** | The Pixel 10's modem picks its 5G capability profile from a network table that has no entry for Sri Lanka (MCC 413), so it reported no 5G band combinations and the network never added 5G. The new **5G band patch** lists the country under a 5G profile. Field-tested on Dialog: 5G NSA on B1 + B3 + B41 + n78, up to 535 Mbps down |
| **Manual patches** | Install the original carrier database fix, the new 5G band patch, or both, and remove either one |
| **Clear Glass design** | A new iOS-style look across the app with Inter type, system colours and inset grouped lists |
| **Pixel 10 field run** | Field Test can run a 5-minute 5G test with modem logs, speed tests and signal samples, saved to one ZIP |
| **Thank you, and Fund this project** | Special thanks to Sanjana Perera of S & R Technologies and Cellular for lending the Pixel 10 Pro XL, and a LankaQR funding section in About |

### Which patch does a phone need?

| Phone | What it tells the tower | What Fix 5G installs |
| --- | --- | --- |
| Pixel 6, 6a, 7, 7 Pro, 7a, 8 | The modem builds its own 5G capability report | Carrier settings and the original carrier database fix |
| Pixel 9 / 10 on a network the modem's table lists | The carrier's 5G profile | Carrier settings and the original carrier database fix |
| Pixel 9 / 10 on a network the table does not list (e.g. Sri Lanka) | No 5G bands, so no 5G | Carrier settings, the original fix **and** the 5G band patch |

Both patches need root. **With a Sri Lankan SIM no Pixel gets 5G without root:** Pixel 6, 7 and 8 need the carrier database (`cfg.db`) patch, and Pixel 9 and 10 need both patches. VoLTE and LTE+ still work without root. In other countries root may be needed for 5G.

The 5G band patch is applied automatically only where it was verified on air (Sri Lanka, MCC 413). For other countries it is offered under **Manual patches**.

The optimized release APK is signed with the established public release identity and verified after publication; see the [verification details](docs/release-guide.md#public-apk-verification).

## Requirements and access

The app targets Tensor Pixels from Pixel 6 through Pixel 10 and includes support for Android 16, Android 17 and Android 18 up to Beta 2. Device, firmware and carrier behavior varies. Development and field testing have included a Pixel 7 Pro running Android 17 and Android 18 Beta 1; this does not establish validation of every model or carrier.

| Backend | Available scope |
| --- | --- |
| Root: Magisk, KernelSU / KernelSU Next, or APatch | Supported IMS and radio controls, privileged diagnostics, and regional modem patch installation through the module manager |
| Built-in access: no root, no other app; pair once with Wireless debugging | Supported Android-side IMS and radio configuration and diagnostics; cannot install or mount the vendor modem database |
| Shizuku app | The same as built-in access. On Android 17 official Shizuku 13.6 lists no apps; use a build that supports it, or built-in access |

KernelSU users must grant Superuser access to Pixel IMS 5G. This app's single-file modem module does not require a mounting metamodule. Band and radio requests still depend on what the firmware exposes and accepts.

## Install or update

1. Download [Pixel-IMS-5G-v2.4.4.apk](https://github.com/barrylk/Pixel-IMS-5G/releases/download/v2.4.4/Pixel-IMS-5G-v2.4.4.apk).
2. Install it over an existing public GitHub release, or install it as a new app.
3. Open Pixel IMS 5G and choose **built-in access**, Root or the Shizuku app. For built-in access tap **Start pairing**, turn on Wireless debugging, open **Pair device with pairing code** and type the code into the app's notification.
4. Select the intended SIM and review Setup. Start with **Automatic** bands and a normal LTE + NR preference.
5. Use the action offered for a failing Setup check, then inspect the actual network state.

**Locally signed test builds need an APK signed with their original local key.** Android will reject the public APK as an in-place update if the installed app uses a different certificate. See the [update guide](docs/release-guide.md#choose-the-correct-apk) before uninstalling anything.

## Regional modem patch

The experimental patch validates the current Tensor firmware database, patches a copy and stages a reversible module. It does not write modem NV/EFS or spoof SIM, PLMN or Wi-Fi country values.

- **KernelSU / KernelSU Next:** the boot module binds only `/vendor/firmware/carrierconfig/cfg.db`, validates hashes and SELinux labels, and remounts it read-only. Mount validation failures trigger rollback and a recorded status.
- **Magisk / APatch:** the existing systemless module installation path is retained.
- **Firmware changes or an inactive old KernelSU overlay:** use **Revalidate for this firmware**, review the confirmation, install and reboot when requested.
- **After reboot:** require **Patch active** in the app before treating the patch as mounted. An installed module alone does not prove activation.

- **5G band patch (Pixel 9 / 10):** a second module, `pixelims5g_uecap`, binds only `/vendor/firmware/uecapconfig/ap_plmn_mapping.binarypb` with the same hash, label and rollback checks. The app rebuilds the table byte for byte and only appends the country wildcard to the `IN_GEN` profile. The modem reads it at boot, so reboot after installing.

Mounting the database does not prove the network accepted an NR connection. Coverage, carrier provisioning, hardware support and network policy still determine whether 5G attaches.

## Features

- **Setup checks:** access, SIM and IMS readiness, NR settings, band selection, modem patch state and observed connectivity, with actions for checks that need attention.
- **Per-SIM controls:** VoLTE, VoWiFi, VoNR, NSA/SA configuration, CarrierConfig editing, IMS restart and recovery.
- **Bands and LTE+:** automatic bands, supported LTE/NR restrictions, carrier-aggregation diagnostics and Easy Mode. The modem and network select the actual serving bands and CA combination.
- **Live network monitoring:** serving and nearby cells, LTE anchors and NR evidence, signal measurements and history, and radio-state transitions.
- **Field-test exports:** timed samples, callback timelines, NR/EN-DC state, relevant CarrierConfig values and available sanitized root diagnostics.
- **Root tools:** VoWiFi repair, status-bar indicators, privileged evidence and reversible Android-side radio configuration.
- **Updates and interface:** GitHub release checks and downloads, light/dark/system themes and the liquid-glass interface.

## Check whether 5G is connected

Use Network monitoring or the standard field test while mobile data is enabled. The app distinguishes LTE carrier aggregation, advertised NR availability, active NSA and active SA.

A **5G status-bar icon**, **NR available** flag or **mounted patch** alone does not establish an active 5G connection. Look for connected NR state or serving NR evidence. Field-test reports now explain missing observations, cross-SIM conflicts and unmatched physical-channel snapshots separately.

Keep bands automatic for initial testing. SA/NR-only settings can remove calls, SMS or data where standalone service is unavailable. Use Undo or the app's recovery controls if a change removes service.

### Earlier field result

An earlier Dialog Sri Lanka capture on a Pixel 7 Pro recorded LTE B3 + B1 + B41 aggregation with an n78 NSA secondary cell. These images are historical field evidence, not a new 2.2.6 acceptance test or a speed guarantee.

| NSA field capture | Speed test from that field session |
| --- | --- |
| ![Dialog LTE CA and 5G NSA n78 on Pixel 7 Pro](docs/screenshots/dialog-5g-nsa-n78-field-result.jpeg) | ![Dialog field speed test](docs/screenshots/dialog-5g-nsa-speedtest-field-result.jpeg) |

## Troubleshooting

| Symptom | First checks |
| --- | --- |
| Root does not connect | Confirm the app's Superuser permission and profile in the root manager, then retry |
| KernelSU patch installed but inactive | Read the boot-mount status; revalidate an old overlay or changed firmware, then reboot |
| APK will not update the installed app | Check signing identity; a locally signed test build needs its original key |
| 5G icon but LTE measurements | Run a field test and inspect connected NR / serving NR evidence |
| Service lost after changing bands or mode | Restore Automatic bands or use Undo/recovery |
| Shizuku settings unavailable | Follow the message on Home, or switch to built-in access in About › Change access mode |
| Built-in access is off | Connect to Wi-Fi. On Android 18 turn on Wireless debugging, then reopen the app |
| VoLTE is on but calls use 2G/3G | Restart once. If Wi-Fi calling is preferred but your carrier does not support it, switch Wi-Fi off briefly or prefer mobile network. Otherwise ask your carrier whether VoLTE is active on the SIM |

Reports exclude phone number, IMSI and ICCID, but cell IDs and measurements can indicate approximate location. Review exports before sharing them in [issues](https://github.com/barrylk/Pixel-IMS-5G/issues).

## Build and documentation

Build with **JDK 17**, Android SDK **36**, build tools **36.0.0** and the full Android 36 API jar required for hidden telephony APIs. The release variant uses R8 and resource shrinking.

- [Build and signing instructions](docs/building.md)
- [Install, update and APK verification](docs/release-guide.md)
- [Complete changelog](CHANGELOG.md)
- [2.2.6 source reconciliation and validation](docs/release-2.2.6-provenance.md)
- [Technical overview](PIXEL_IMS_5G.md)

## Developer and support

Developed by **Nadeeja Nirmala**.

[GitHub](https://github.com/barrylk) · [Facebook](https://www.facebook.com/nirmalafromslk/) · [Bug reports and feedback](https://github.com/barrylk/Pixel-IMS-5G/issues)

### Special thanks

**[Sanjana Perera](https://www.facebook.com/share/1A6pZhnFNU/)** of S & R Technologies and Cellular lent his Pixel 10 Pro XL, which made it possible to find and fix the Pixel 10 5G issue. Thank you!

### Fund this project

Pixel IMS 5G has been free from the start. Behind each fix are late nights, borrowed phones and long walks to the nearest 5G tower to test one more time. If this app gave you back calls, LTE+ or 5G, your support, big or small, keeps it going.

**Current goal:** a better development setup, so new fixes, new Pixels and new features reach you faster.

<p align="center"><img src="assets/fund/lankaqr.jpg" alt="LankaQR code for contributions" width="240"><br><sub>Scan with any LankaQR banking app</sub></p>

## Origin and license

Pixel IMS 5G is based on the original GPL project [kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch) and the work of its community contributors. Tensor wildcard/PTCRB `cfg.db` mapping research is credited to [vchikalkin/Pixel-Modem-Fix](https://github.com/vchikalkin/Pixel-Modem-Fix) and [Displax/modem-fix](https://github.com/Displax/modem-fix). This app independently validates and patches the current firmware database and does not redistribute either project's database or binary tools.

This modified project remains licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE). Pixel is a trademark of Google LLC. This is an unofficial community project and is not affiliated with Google or any mobile carrier.
