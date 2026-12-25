<div align="center">

<img src="docs/screenshots/brand-icon-banner.png" alt="HikView TV Icon and Android TV Banner" width="760" />

# HikView TV

**A native Android TV OS & Google TV app for watching Hikvision NVRs from the sofa with your TV remote.**

[![Latest Release](https://img.shields.io/github/v/release/TheWaev/hikvision-tv?color=D71820&label=Download%20APK&style=for-the-badge)](https://github.com/TheWaev/hikvision-tv/releases/latest)
[![Android TV](https://img.shields.io/badge/Android%20TV-API%2026%2B-15803D?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-14181F?style=for-the-badge&logo=kotlin&logoColor=white)](#building-from-source)
[![LibVLC](https://img.shields.io/badge/Video-LibVLC%20RTSP-D71820?style=for-the-badge)](#architecture--protocols)

[Download Latest APK](https://github.com/TheWaev/hikvision-tv/releases/latest) • [Screenshots](#screenshots) • [Features](#features) • [TV Remote Guide](#tv-remote-controls) • [Setup & Sideloading](#installation--setup)

</div>

---

## Why HikView TV?

Most CCTV apps are built for phones and fight you on a TV remote. **HikView TV** is built from the ground up for **10-foot Android TV & Google TV living-room screens** (including **Chromecast with Google TV 4K**): crisp D-pad focus navigation, automatic LAN NVR discovery, phone QR setup so you never fight an on-screen keyboard, smooth multi-camera grids, floating corner PiP over YouTube or Netflix, and full ISAPI recordings playback.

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
| **Native Android TV OS** | Appears directly on the Android TV / Google TV home screen (`LEANBACK_LAUNCHER` + TV banner), keeps the screen awake while monitoring, and supports full D-pad & channel-key control. |
| **Flexible Live Views** | Switch between **`1×1`**, **`2×2`**, **`3×3`**, **`4×4`**, and **`1+7` Spotlight** (1 large hero camera + up to 7 surrounding cameras). |
| **Multi-NVR Combined View** | Combine cameras from **multiple Hikvision NVRs** into a single grid (`All NVRs`), pick and reorder cameras across NVRs, with NVR-tagged tiles and automatic per-camera routing for HD full screen, PTZ, PiP, and recordings. |
| **Auto-Cycling Pages** | Automatically cycles through multi-page grids (e.g. 7 cameras across 2 pages of `2×2`) with configurable page dwell time (`5s`–`5m` presets or ±1s/±5s/±10s fine-tuning), live countdown, and instant **Pause / Resume**. |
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
| **`Play / Pause`** | Pause / Resume grid auto-cycling | — |
| **`Back`** | Dismiss dialog | Hide HUD → Return to Live Grid |
| **`Home`** | — | Shrink active camera into Picture-in-Picture (native PiP devices) |

---

## Installation & Setup

### Requirements
- **Android TV / Google TV** running **Android 8.0 (API 26) or newer** (32-bit `armeabi-v7a` and 64-bit `arm64-v8a` included).
- A **Hikvision NVR** reachable over LAN, VPN, or DDNS with **ISAPI** and **RTSP** enabled (on by default on Hikvision NVRs).
- **Stream Encryption (Stream Key) turned OFF** on the NVR (see below).

> [!IMPORTANT]
> **Make sure Stream Encryption (Stream Key) is turned OFF on your NVR.**
> Hikvision's Stream Encryption / Stream Key uses a proprietary format that standard RTSP players (including LibVLC) cannot decrypt. If you can view cameras in Hik-Connect on your phone but HikView TV shows *"Stream unavailable"* or a blank feed, disable it on your NVR:
> 1. Open your Hikvision NVR web interface or the monitor connected to the NVR.
> 2. Go to **Configuration → Network → Advanced Settings → Platform Access** (or **Hik-Connect**).
> 3. Untick **Enable Stream Encryption** (the setting linked to your camera Stream Key / Verification Code) and click **Save**.
>
> *Hik-Connect on your phone continues to work normally with Stream Encryption disabled.*

### 1. Sideload the APK
1. Grab the latest `HikViewTV-v*.apk` from [**GitHub Releases**](https://github.com/TheWaev/hikvision-tv/releases/latest).
2. Install it onto your TV using **Downloader**, **Send Files to TV**, a USB drive, or ADB:
   ```bash
   adb install -r HikViewTV-v2.1.0.apk
   ```
3. Launch **HikView TV** straight from your Android TV / Google TV Apps row.

### 2. Connect Your NVR
- **Fastest way**: Scan the **Quick Phone Setup** QR code on screen with your phone (on the same Wi-Fi) to tap a discovered NVR and type your password in seconds.
- **TV remote way**: Pick your discovered NVR under **NVRs on Network**, enter your username/password, press **Test Connection**, and click **Save & View Cameras**.

### Tip for Chromecast with Google TV 4K (Floating PiP)
- Google disables native Android PiP on Chromecast 4K, so the first time you press **PiP**, follow the on-screen prompt to allow **Display over other apps** (`Settings → Apps → Special app access → Display over other apps → HikView TV → Allow`). Reopen **HikView TV** at any time to close the floating corner camera.

---

## Architecture & Protocols

- **UI**: 100% **Kotlin + Jetpack Compose** with Material 3, dedicated TV `Dialog` focus isolation, and responsive layout adaptation across 720p compact (`853×480dp`), 1080p standard (`960×540dp`), and 4K TV viewports.
- **Video Engine**: **LibVLC (`3.6.5`)** with per-stream RTSP TCP/UDP transport, late-frame dropping, staggered tile startup, `TextureView` compositing across all views, and off-thread native player teardown.
- **Hikvision Integration**: Built-in **RFC 2617 HTTP Digest** client (`OkHttp`) talking directly to Hikvision ISAPI (`/ISAPI/System/deviceInfo`, `/ISAPI/Streaming/channels`, `/ISAPI/ContentMgmt/InputProxy/channels`, `/ISAPI/ContentMgmt/search`, `/ISAPI/PTZCtrl/channels/{id}/continuous`).
- **Storage**: Multiple NVR profiles, custom camera order, grid layout, PiP corner/size, and auto-cycle preferences stored locally via **Jetpack DataStore** + `kotlinx.serialization`.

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
