<div align="center">

<img src="docs/screenshots/brand-icon-banner.png" alt="HikView TV Icon and Android TV Banner" width="760" />

# HikView TV

**A native Android TV, Google TV & Fire TV app for watching one or more Hikvision NVRs from the sofa with your TV remote.**

[![Latest Release](https://img.shields.io/github/v/release/TheWaev/HikView-TV?color=D71820&label=Download%20APK&style=for-the-badge)](https://github.com/TheWaev/HikView-TV/releases/latest)
[![Android TV & Fire OS](https://img.shields.io/badge/Android%20TV%20%2F%20Fire%20OS-API%2026%2B-15803D?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-14181F?style=for-the-badge&logo=kotlin&logoColor=white)](#building-from-source)
[![LibVLC](https://img.shields.io/badge/Video-LibVLC%20RTSP-D71820?style=for-the-badge)](#architecture--protocols)

[Download Latest APK](https://github.com/TheWaev/HikView-TV/releases/latest) • [Screenshots](#screenshots) • [Features](#features) • [TV Remote Guide](#tv-remote-controls) • [Setup & Sideloading](#installation--setup)

</div>

---

## Why HikView TV?

Most CCTV apps are built for phones and fight you on a TV remote. **HikView TV** is built from the ground up for **10-foot Android TV, Google TV, and Fire TV living-room screens** (including **Chromecast with Google TV 4K** and **Fire TV Stick / Fire OS 7+**): crisp D-pad focus navigation, automatic LAN NVR discovery, phone QR setup so you never fight an on-screen keyboard, smooth multi-camera grids across **one or multiple NVRs**, floating corner PiP over YouTube or Netflix, and full ISAPI recordings playback.

---

## Screenshots

### Live Monitoring: `1+7` Spotlight & `2×2` Auto-Cycling Grid
<table>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/live-spotlight-1plus7.png" alt="1+7 Spotlight Camera Layout" />
      <p align="center"><b>1+7 Spotlight View</b> — One large 16:9 main camera with up to 7 surrounding feeds. Press <b>OK</b> on any small camera to swap it into the main view.</p>
    </td>
    <td width="50%">
      <img src="docs/screenshots/live-grid-2x2.png" alt="2x2 Live Grid with Auto-Cycle" />
      <p align="center"><b>2×2 Multi-Page Grid & Auto-Cycle</b> — Smooth LQ sub-streams with automatic page cycling, live countdown, and instant Pause/Resume.</p>
    </td>
  </tr>
</table>

### Multi-NVR Combined View (`All NVRs`) & Quick Switcher
<table>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/multi-nvr-grid.png" alt="Multi-NVR Combined Live Grid" />
      <p align="center"><b>Combined Multi-NVR Grid</b> — Mix and reorder cameras from multiple Hikvision NVRs in one grid, with NVR-prefixed labels and automatic per-camera routing.</p>
    </td>
    <td width="50%">
      <img src="docs/screenshots/nvr-switcher.png" alt="Switch NVR and Multi-NVR View Dialog" />
      <p align="center"><b>Instant NVR Switcher</b> — Click the top-left NVR pill to jump between <b>All NVRs</b>, any individual NVR, or add another NVR without leaving the live view.</p>
    </td>
  </tr>
</table>

### Setup, Recordings Playback & Full-Screen HUD
<table>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/setup-screen.png" alt="Setup Screen with Phone QR and LAN Auto-Discovery" />
      <p align="center"><b>Zero-Friction TV Setup</b> — Scan the QR code from your phone on the same Wi-Fi, or pick a discovered Hikvision NVR via SADP / ONVIF.</p>
    </td>
    <td width="50%">
      <img src="docs/screenshots/recordings-playback.png" alt="Recordings Playback" />
      <p align="center"><b>Recordings Playback</b> — Browse clips by camera and day via Hikvision ISAPI with ±30s skip, 1×/2×/4× speed, and full-screen playback.</p>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/fullscreen-hud.png" alt="Full Screen HD Live Camera and PTZ HUD" />
      <p align="center"><b>Full-Screen HD & PTZ</b> — Switch HD/SD on the fly, toggle sound, launch floating PiP, or pan/tilt/zoom with the TV remote.</p>
    </td>
    <td width="50%">
      <img src="docs/screenshots/grid-editor.png" alt="Grid Cameras and Order Editor" />
      <p align="center"><b>Custom Grid Editor</b> — Choose which cameras appear in your grid and reorder slots with D-pad Up/Down.</p>
    </td>
  </tr>
</table>

<details>
<summary><b>Auto-Cycle Timer Picker Dialog</b></summary>
<p align="center">
  <img src="docs/screenshots/autocycle-dialog.png" alt="Auto-Cycle Timer Dialog" width="720" />
</p>
</details>

---

## Features

| Area | Capabilities |
| :--- | :--- |
| **Android TV, Google TV & Fire TV** | Appears directly on the TV home screen (`LEANBACK_LAUNCHER` + TV banner), keeps the screen awake while monitoring, supports full D-pad & channel-key control, and ships as a compact ~55 MB ARM-only APK (v1+v2+v3 signed) for **Android 8.0+ / Fire OS 7+**. |
| **Flexible Live Views** | Switch between **`1×1`**, **`2×2`**, **`3×3`**, **`4×4`**, and **`1+7` Spotlight** (1 large hero camera + up to 7 surrounding cameras). |
| **Multi-NVR Combined View** | Combine cameras from **multiple Hikvision NVRs** into a single grid (`All NVRs`), pick and reorder cameras across NVRs, save an independent layout and auto-cycle timer, keep online NVRs streaming if one drops offline, and route HD full screen, PTZ, PiP, and recordings automatically to each camera's NVR. |
| **Auto-Cycling Everywhere** | Automatically cycles through multi-page grids (e.g. 7 cameras across 2 pages of `2×2`), **Full Screen**, **native PiP**, and **floating corner PiP** with configurable dwell time (`5s`–`5m` presets or ±1s/±5s/±10s fine-tuning), live countdown, automatic pause during PTZ, and instant **Pause / Resume**. |
| **Custom Camera Order** | Hide unused channels and put your most important cameras (like Front Door & Driveway) into slots `#1` and `#2`. |
| **Chromecast 4K Tuned** | Forces lightweight LQ sub-streams with software decode on `TextureView` for multi-camera grids so 2 GB RAM devices never exhaust hardware decoders or freeze; switches cleanly to hardware-decoded HD in full screen. |
| **Single-Camera PiP** | Uses native Android TV PiP where supported, and automatically falls back to a **floating corner camera overlay** on devices like Chromecast with Google TV 4K (configurable corner & size) so YouTube, Netflix, and live TV stay smooth. |
| **Phone QR & LAN Discovery** | Automatically discovers NVRs via **Hikvision SADP** (`239.255.255.250:37020`) and **ONVIF WS-Discovery** (`239.255.255.250:3702`), plus hosts a temporary local phone setup page via QR code. |
| **Full-Screen Live & PTZ** | Auto-hiding HUD with live clock, HD/SD toggle, audio mute/unmute, quick camera flipping, and continuous PTZ pan/tilt/zoom via Hikvision ISAPI. |
| **Recordings Playback** | Queries NVR recordings over ISAPI (`/ISAPI/ContentMgmt/search`) for the past 7 days with play/pause, `−30s`/`+30s` skip, `1×`/`2×`/`4×` speed, and full-screen view. |

---

## TV Remote Controls

| Button | In Live Grid | In Full Screen |
| :--- | :--- | :--- |
| **`OK` / `Select`** | Open focused camera Full Screen (in `1+7`: swaps small cam into Main) | Show / hide HUD controls |
| **`↑` / `↓` / `←` / `→`** | Navigate camera tiles & top bar controls | Flip cameras (`←`/`→`) or Pan/Tilt when PTZ mode is active |
| **`CH+` / `CH−`** | Next / Previous grid page | Next / Previous camera (or Zoom +/− in PTZ mode) |
| **`1` – `9`** | Jump straight to camera 1–9 | Jump straight to camera 1–9 |
| **`Play / Pause`** | Pause / Resume grid auto-cycling | Pause / Resume Full-Screen auto-cycling |
| **`Back`** | Dismiss dialog | Hide HUD → Return to Live Grid |
| **`Home`** | — | Shrink active camera into Picture-in-Picture (native PiP devices) |

---

## Installation & Setup

### Requirements
- **Android TV, Google TV, or Amazon Fire TV** running **Android 8.0 / Fire OS 7 (API 26) or newer** (~55 MB ARM-only APK including 32-bit `armeabi-v7a` and 64-bit `arm64-v8a`, with v1 + v2 + v3 signing for Fire OS compatibility). *Note: Fire TV Stick 4K Select runs Amazon's Linux-based Vega OS, which cannot install Android APKs.*
- A **Hikvision NVR** (or multiple NVRs) reachable over LAN, VPN, or DDNS with **ISAPI** and **RTSP** enabled (on by default on Hikvision NVRs).
- **Stream Encryption (Stream Key) turned OFF** on each NVR (see below).

> [!IMPORTANT]
> **Two quick NVR checks if cameras show *"RTSP stream rejected or unreachable"*:**
> 1. **Turn OFF Stream Encryption (Stream Key)**: Hikvision's Stream Encryption uses a proprietary format that standard RTSP players (including LibVLC) cannot decrypt. Open your NVR web UI or local monitor → **Configuration → Network → Advanced Settings → Platform Access (Hik-Connect)** → untick **Enable Stream Encryption** → **Save**. *(Hik-Connect on your phone continues to work normally with it off.)*
> 2. **Set RTSP Authentication to `digest/basic`**: Newer Hikvision I-series firmware (and Fire TV Stick 4K Max setups) can reject strict `digest`-only RTSP handshakes. Open **Configuration → System → Security → Authentication** on your NVR and switch **RTSP Authentication** from `digest` to **`digest/basic`**, then click **Save**.

### 1. Sideload the APK
1. Grab the latest `HikViewTV-v*.apk` from [**GitHub Releases**](https://github.com/TheWaev/HikView-TV/releases/latest).
2. On **Fire TV Stick (Fire OS 7+)**, ensure **Install unknown apps** is turned **On** for **Downloader** under `Settings → My Fire TV → Developer Options → Install unknown apps`.
3. Install the APK onto your TV using **Downloader**, **Send Files to TV**, a USB drive, or ADB:
   ```bash
   adb install -r HikViewTV-v2.2.0.apk
   ```
4. Launch **HikView TV** straight from your Android TV, Google TV, or Fire TV Apps row.

### 2. Connect Your NVR
- **Fastest way**: Scan the **Quick Phone Setup** QR code on screen with your phone (on the same Wi-Fi) to tap a discovered NVR and type your password in seconds.
- **TV remote way**: Pick your discovered NVR under **NVRs on Network**, enter your username/password, press **Test Connection**, and click **Save & View Cameras**.

### 3. Combine Multiple NVRs (`All NVRs` View)
1. Add a second NVR in **NVR** Setup (click **New NVR** in the top right, or **+ Add Another NVR** from the NVR switcher, or scan the QR code from your phone).
2. Click the **NVR name** pill in the top-left corner of the Live Grid (or **All NVRs** in Setup) to open **Switch NVR / Multi-NVR View** and select **All NVRs**.
3. Open **Cams** while in **All NVRs** mode to hide or reorder cameras from different NVRs into any slot. Each tile displays its NVR prefix (e.g. `House · 01 Front Door`), and Full Screen HD/SD, PTZ, PiP, and **Clips** automatically connect to whichever NVR owns that camera. If one NVR goes offline, the remaining NVRs keep streaming with a slim top notice.

### Tip for Chromecast with Google TV 4K (Floating PiP)
- Google disables native Android PiP on Chromecast 4K, so the first time you press **PiP**, follow the on-screen prompt to allow **Display over other apps** (`Settings → Apps → Special app access → Display over other apps → HikView TV → Allow`). Reopen **HikView TV** at any time to close the floating corner camera.

---

## Architecture & Protocols

- **UI**: 100% **Kotlin + Jetpack Compose** with Material 3, dedicated TV `Dialog` focus isolation, and responsive layout adaptation across 720p compact (`853×480dp`), 1080p standard (`960×540dp`), and 4K TV viewports.
- **Video Engine**: **LibVLC (`3.6.5`)** with per-stream RTSP TCP/UDP transport, late-frame dropping, staggered tile startup, `TextureView` compositing across all views, and off-thread native player teardown.
- **Hikvision Integration**: Built-in **RFC 2617 HTTP Digest** client (`OkHttp`) talking directly to Hikvision ISAPI (`/ISAPI/System/deviceInfo`, `/ISAPI/Streaming/channels`, `/ISAPI/ContentMgmt/InputProxy/channels`, `/ISAPI/ContentMgmt/search`, `/ISAPI/PTZCtrl/channels/{id}/continuous`).
- **Storage**: Multiple NVR profiles, independent single-NVR and `All NVRs` camera order/layouts, PiP corner/size, and auto-cycle preferences stored locally via **Jetpack DataStore** + `kotlinx.serialization`.

---

## Building from Source

Requires **JDK 17** and the **Android SDK**.

```bash
# Run all unit tests
./gradlew testDebugUnitTest

# Build the installable release APK
./gradlew assembleRelease
```

The signed APK is output to:

```text
app/build/outputs/apk/release/app-release.apk
```

### Multi-Resolution UI Previews
You can render fresh PNG previews of every screen at 720p compact, 1080p standard, and spacious TV dimensions directly on the JVM (no emulator required):

```bash
HIKVIEW_PREVIEW_DIR=./preview-out ./gradlew testDebugUnitTest \
  --tests "app.hikviewtv.UiPreviewScreenshotTest" --rerun-tasks
```
