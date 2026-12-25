# HikView TV

An Android TV OS app built for viewing **Hikvision NVRs** from the sofa with a TV remote.

## Features

- **Native Android TV OS app**: Appears directly on the Android TV / Google TV home screen (`LEANBACK_LAUNCHER` + TV banner), keeps the screen awake while watching, and works cleanly with a D-pad remote.
- **Automatic Local NVR Discovery**: Scans the local network using Hikvision SADP (`239.255.255.250:37020`) and ONVIF WS-Discovery (`239.255.255.250:3702`) to find the NVR automatically.
- **Phone QR Quick Setup**: Scan the QR code shown on the TV setup screen from any phone on the same Wi-Fi to type the NVR IP, username, and password instead of pecking at an on-screen TV keyboard.
- **Multi-Camera Live Grid**: Switch between `1×1`, `2×2`, `3×3`, and `4×4` layouts with automatic paging. Uses sub-streams in multi-camera grids for smooth decoding and switches to full HD main stream in single-camera full screen.
- **Picture-in-Picture (PiP)**: Float any single camera in the corner of Android TV / Google TV while watching other apps, with remote PiP actions for Previous Camera, Next Camera, and Sound On/Off. Pressing Home while watching a camera full screen automatically shrinks it into PiP.
- **Full-Screen Live & PTZ**: Press `OK` on any camera for full-screen HD, flip cameras with `←`/`→` or `CH+`/`CH−`, jump straight to cameras with number keys `1`–`9`, toggle sound or HD/SD stream, and control PTZ cameras via Hikvision ISAPI.
- **Recordings Playback**: Browse recorded clips by camera and date via Hikvision ISAPI (`/ISAPI/ContentMgmt/search`), with play/pause, ±30s skip, `1×`/`2×`/`4×` speed, and full-screen playback.
- **Reliable RTSP Playback**: Powered by LibVLC over RTSP TCP with automatic stream reconnection.

## Requirements

- Android TV / Google TV (Android 8.0 / API 26 or newer).
- Hikvision NVR reachable over LAN (or VPN / DDNS + forwarded HTTP & RTSP ports) with ISAPI and RTSP enabled (default on Hikvision NVRs).

## Building the APK

```bash
./gradlew assembleRelease
```

The installable APK is written to:

```text
app/build/outputs/apk/release/app-release.apk
```
