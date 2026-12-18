# Nebula Guard

**An Android security toolbox that works entirely offline: device checkup, app scanning, device info, network diagnostics, Root tools and packet-capture helpers.**

Mint-green cards on white, high feature density without ads, without stacked red/yellow scare banners, and without uploading your data.

[![Release](https://img.shields.io/badge/release-2.1.0-2FBF9B)](https://github.com/yzOnline/nebula-guard/releases/latest)
[![Platform](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](#install)
[![Java](https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white)](#build)
[![License](https://img.shields.io/badge/license-MIT-3DA639)](#license)

**简体中文** | [English](README.en.md)

## Quick start

1. Open the [latest release](https://github.com/yzOnline/nebula-guard/releases/latest) and download `NebulaGuard-x.y.z.apk`.
2. Allow "install unknown apps" on your phone, then install and open it.
3. The first launch runs a checkup. Pick **Emergency** for a fast high-risk-only pass, or **Full audit** for the deepest scan.

Current version **2.1.0 (versionCode 11)**, package `com.nebula.guard`, Android 7.0 (API 24) and above.

## What's new in 2.1.0

- **Update check** against GitHub Releases: API first, automatic fallback to the `releases/latest` 302 redirect when the unauthenticated limit (60/h) is hit. Checked at most once per two days, and the dialog can be dismissed or that version skipped.
- **Per-app permission list** in the app sheet: see exactly which sensitive permissions an app holds.
- **Export a scan summary** as plain text (share sheet, nothing written to disk).
- **Crash guard**: uncaught exceptions are written to private storage and surfaced on next launch.

## 2.0.0: UI layer rewritten from scratch

- **Three layers**: core engines (scan, audit, self-check, device info, tools) -> data (settings/history/trust/hash) -> UI built on native Views.
- **The 1,700-line hand-drawn canvas is gone.** Scrolling, fling and hit-testing are handled by the framework now.
- **The search bar can never be covered**: it sits above the app list, not on top of it.
- **App list is a real ListView**: only visible rows are created; search by name or package, filter All / Risky / Trusted.
- **Press feedback everywhere**: ripple plus a 0.96 scale-down that springs back on release.
- Package name, signing certificate and stored data are unchanged, so 1.x upgrades in place.

## What's new in 1.6.0

- **Permission Audit screen**: reachable from the Privacy page, lists 16 sensitive permissions (SMS, call log, contacts, background location, microphone, camera, all-files access, overlay, install packages, usage access, accessibility, device admin).
- **Counts actual grants** via `checkPermission`, third-party apps counted separately from system apps.
- **Permission stacking**: any app holding 3+ sensitive permissions is listed, with a 0-100-ish permission score.
- **One-tap jump** to the matching system settings page.
- Everything is computed in memory; nothing leaves the device.

## What it does

| Module | Capability |
| --- | --- |
| Checkup & scan | Permissions, Root, SELinux, ADB, security patch, VPN/proxy; quick and deep modes |
| Engine center | Five engines: behavior heuristics, APK structure, SHA-256 signature matching, integrity, network environment |
| Three modes | Emergency (high risk only), Normal (daily), Full audit (includes self-integrity) |
| Capture center | Traffic counters, VPN/proxy/tool detection, explicit launch of HttpCanary / ProxyPin / Reqable / PCAPdroid |
| Device info | Hardware, system, storage and network details |
| Tool mounting | Launches external Root managers and network-debugging apps without reading their data |
| Privacy | No account, no analytics SDK, no upload of scan results |

## Install

- Download the APK from [Releases](https://github.com/yzOnline/nebula-guard/releases); signed with v2 + v3.
- Updating over the same signing key keeps settings and scan history; switching from another signer requires uninstalling first.
- Some ROMs restrict "install unknown apps" and background autostart; whitelist the app in system settings after installing.

## Build

JDK 17 and Android SDK 33:

```bash
gradle assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk`. Release builds are unsigned by default — configure your own keystore locally; certificates and passwords never enter the repository.

## Known limitations

- Local scanning is heuristic, not a cloud virus-database scan.
- The APK structure engine is a fast triage, not a dynamic sandbox; packer signatures change over time.
- Root detection depends on the device's `su` implementation; well-hidden Root may be missed.
- Tool mounting only launches other apps; it does not read their processes, certificates or traffic.
- Cloud capture is not wired to a collector yet — the app only shows the entry and an explanation, and never uploads silently.
- Built and verified without a real Android device or emulator: compilation and v2/v3 signature checks only.

## Feedback

Open an [issue](https://github.com/yzOnline/nebula-guard/issues) with device model, Android version, scan mode and steps. English is fine.

## License

MIT. See [LICENSE](LICENSE).
