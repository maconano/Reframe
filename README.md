# Reframe

An Android video library and player that finds the **real picture inside every video**: it strips baked-in bars, picks the best rotation (0°, 90° or 270°) and reframes the clip to make the most of your screen. Everything runs on-device.

<p align="center">
  <img src="docs/screenshots/app-home.jpg" width="220" alt="Home">&nbsp;&nbsp;<img src="docs/screenshots/app-player.jpg" width="220" alt="Smart fit playback">&nbsp;&nbsp;<img src="docs/screenshots/app-smart-layout.jpg" width="220" alt="Smart layout">
</p>
<p align="center">
  <img src="docs/screenshots/app-stats.jpg" width="220" alt="Stats">&nbsp;&nbsp;<img src="docs/screenshots/app-videos.jpg" width="220" alt="Videos">&nbsp;&nbsp;<img src="docs/screenshots/app-video-details.jpg" width="220" alt="Video details">
</p>
<p align="center"><sub>Home · Smart fit playback · Smart layout &nbsp;|&nbsp; Stats · Videos · Video details</sub></p>

## Features

- **Smart fit / Fill / Original** — removes detected bars, auto-rotates for the largest picture and either fits (every pixel kept) or fills (zooms to cover) the screen.
- **Library** — device videos via MediaStore, SAF imports and three bundled demo clips; search, filters, sort, folders, grouped grid with a fast scroller.
- **Player** — Media3 ExoPlayer, immersive bars; double-tap sides to seek ±5/10 s and centre to play or pause; swipe for brightness, volume (1 % steps) and seeking with a live frame preview; each gesture can be switched off in Settings; drag the slim scrub bar for an instant cropped preview bubble; speed 0.5×–2×; random play; layout button opens a row of Smart fit / Fill / Original plus *Options*; video details sheet.
- **Themes** — Material 3 colour schemes generated from OKLCH seeds: Wallpaper (dynamic colour, Android 12+) plus seven presets (Ember, Ocean, Lagoon, Forest, Violet, Berry, Amber); every surface, icon and control re-tints automatically.
- **Stats** — Today / 7 days / All time: watch time, videos, sessions, 7-day chart, most watched, streak, reframed share, layout usage and a clearable history.
- **On-device analysis** — results cached in Room; the 48 newest videos and new additions are scanned automatically, the rest on demand or via *Analyze all*. A video the device cannot sample is recorded as unsupported instead of staying queued forever.
- **First-run tip** — dismissible welcome card on Home (re-enable in Settings → About).

## How it works

1. **Measure** (`domain/FrameAnalyzer.kt`) — sample frames, detect flat bar columns from the left and right, then rows from the top and bottom; aggregate each side with the median, snap bars under 1.2 % to zero and store a normalised `ContentBounds`.
2. **Solve** (`domain/AdaptiveLayoutEngine.kt`) — for 0°, 90° and 270° compute the contain / cover scale and the translation that re-centres the picture. Smart fit picks the largest contain scale, Fill the smallest cover scale, Original stays untouched.
3. **Apply** (`player/AdaptivePlayerView.kt`) — animate rotation, scale and translation on a TextureView `PlayerView`.

Example on a 1080 × 2400 portrait phone: a 4:3 picture inside a 9:16 frame grows from about 25 % of the screen to **60 %** after a 90° rotation, with every pixel kept.

## Build

Requires JDK 17+ and Android SDK 36. Tested on a Pixel 7 emulator (API 36) and a Galaxy S23 Ultra (Android 17).

```bash
git clone https://github.com/maconano/Reframe.git
cd Reframe
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug         # install on a connected device
./gradlew :app:testDebugUnitTest    # 20 unit tests
./gradlew :app:lintDebug            # 0 errors
```

Debug application id: `com.reframe.player.debug`.

## Project layout

```
app/src/main/java/com/reframe/player/
├── domain/    FrameAnalyzer, AdaptiveLayoutEngine, Geometry
├── data/      Room (analysis, progress, watch_sessions), library, sampler, repositories
├── player/    PlayerViewModel, AdaptivePlayerView, SmartLayoutSheet, VideoInfoSheet
├── ui/        home, videos, stats, settings, library, player, components, theme
├── util/      media permissions
└── MainActivity.kt · ReframeApp.kt
app/src/test/               20 JVM unit tests
app/src/main/assets/demo/   three bundled demo clips
docs/screenshots/           emulator screenshots (bundled demo clips only)
licenses/                   Manrope OFL
```

## Demo clips and licences

- `alpine_lake_43_in_916.mp4` — 4:3 picture in a 9:16 frame; `midnight_drive_43_in_169.mp4` — 4:3 picture pillarboxed in 16:9; `neon_rain_916.mp4` — full-frame 9:16. Generated from the AI stills in `design/demo_stills/`.
- Manrope font under the SIL Open Font License (`licenses/Manrope-OFL.txt`).

## Known limitations

- Detection assumes static, near-uniform bars; animated or gradient bars are handled conservatively.
- Auto rotation tries 0°, 90° and 270°; 180° is available as a manual override.
- DRM-protected or cloud-only media cannot be sampled; watch stats are stored only on the device.

## Version history

- **1.2.0** — No layout jump when system bars hide or return; three-zone double-tap and finer swipe gestures with Settings toggles; slim scrub bar with instant frame preview; layout quick menu; OKLCH theme presets with dynamic colour; more resilient frame sampling and unsupported-video handling; shorter UI copy.
- **1.1.0** — Stats tab with watch-session tracking, first-run welcome tip, random and icon-only layout buttons, video details sheet, uniform 48dp player controls, redesigned adaptive icon.
- **1.0.0** — First release: bar detection and rotation solver, Smart fit / Fill / Original, Home / Videos / Settings, fast scroller, manual analysis controls.
