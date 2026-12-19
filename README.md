# PICXY Recorder

Part of the **PICXY Suite** (`Media`) — a 100% native minimalist Android voice recorder built with **Kotlin** & **Jetpack Compose**.

## Features
- **Liquid Glass UI** powered by [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) + new PICXY color palette + **Inter** typography (`tnum`) + 100% official **Tabler Icons**
- **M4A (AAC-LC)** & **Lossless 16-bit WAV (PCM)** recording with selectable sample rate (`44.1 / 48 kHz`) & bitrate (`128 / 192 / 320 kbps`)
- **Foreground Microphone Service**: continues recording reliably with screen locked or app backgrounded
- **Real-Time 60fps Microphone Waveform** + live **Timestamp Bookmarks** during recording
- **Interactive Waveform Scrubbing Player**: drag-to-seek, variable playback speed (`0.5x`–`2.0x`), `±10s` skip, bookmark jump
- Rename, Favorite, Search, Share via `FileProvider`, Export via Storage Access Framework, and Full Settings Control Center

---

## 🎨 Color Palette

| Role | Hex |
| :--- | :--- |
| Main Background | `#080808` |
| Secondary Background | `#151515` |
| Cards & Panels | `#1B1B1B` |
| Inner Surface | `#202020` |
| Primary White | `#F4F4F0` |
| Secondary White | `#EDEDE8` |
| Soft White | `#E3E3DC` |

## 🏗 Architecture
Compose recorder over MediaRecorder; pure level/format helpers in `RecorderLogic` (unit-tested).

## 🔐 Permissions
- `android.permission.RECORD_AUDIO`
- `android.permission.POST_NOTIFICATIONS`
- `android.permission.FOREGROUND_SERVICE`
- `android.permission.FOREGROUND_SERVICE_MICROPHONE`
- `android.permission.WAKE_LOCK`

All permissions are requested at runtime with an explanation; nothing is uploaded — every operation is local to the device.

## ✅ Testing
- `./gradlew testDebugUnitTest` — level/format helpers — pure JVM, no device needed.
- CI on every push: debug + release assemble, `bundleRelease`, non-blocking osv-scanner dependency report, and SHA-256 checksums published with the GitHub release.

## Liquid Glass UI

Studio identity: dense transport controls on solid surfaces, liquid-glass chrome and dialogs.

- Shared design system in `ui/theme/` (`PicxyColors`, `PicxyTypography`, `PicxyShapes`, `PicxyDimensions`, `PicxyMotion`) and `ui/glass/PicxyGlass.kt` (`GlassSurface`, `GlassButton` variants, `GlassIconButton`, `GlassToggle`, `GlassChip`, `GlassProgress`, `GlassToolbar`, `GlassTabBar`, `GlassDialog`, `glassSheet`, `GlassScrim`).
- Real backdrop rendering via [Kyant0/AndroidLiquidGlass `backdrop` 1.0.0](https://github.com/Kyant0/AndroidLiquidGlass): one `rememberLayerBackdrop` host per activity, `drawBackdrop { vibrancy + blur + lens }` in every glass component — no fake translucency, no generic blur rectangles.
- Every control keeps a **functional opaque fallback** when no backdrop is present; 48dp touch targets, TalkBack roles, reduced-motion springs.
- Monochrome 9-hex palette, Inter typeface, Tabler Outline icons only (see `STANDARDS.md` in the suite).

## License

Licensed under the [GNU General Public License v3.0](LICENSE) — see [LICENSE](LICENSE) for the full text.
