# Nita Studio Android Port

Android version of **Nita's Studio**, the mod editor for Snake Engine (3DS).
Built for **Android 7.0 and up**, on 64-bit and 32-bit phones and tablets.

- Your mods live in the **`NitaStudio`** folder in your phone's storage.
- FFmpeg is included in the APK, so there is nothing else to install.

> This is an early version and it has had little testing on real devices. If something fails, please [open an issue](https://github.com/pspsych/Nita-Studio-Android-Port/issues) with your phone model and Android version.

---

## Download

Get the APK from [**Releases**](https://github.com/pspsych/Nita-Studio-Android-Port/releases).

| File | For |
|---|---|
| `NitaStudio-Android-arm64-v8a.apk` | Almost every current phone (64-bit) |
| `NitaStudio-Android-armeabi-v7a.apk` | Older 32-bit phones |

Not sure which one? Try `arm64-v8a` first. If Android says the app is not compatible, use `armeabi-v7a`.

To install it, open the APK on your phone and allow installs from unknown sources when Android asks.

## File permission

The app checks for file access every time you open it or come back to it, and asks if it is missing. If you say no, the app **does not close**: it works in a private folder, shows a notice, and asks again next time. Once you grant access, anything you made in the private folder moves to `NitaStudio` automatically.

- Android 7 to 10: the standard permission prompt.
- Android 11 and up: the "All files access" screen.

## Touch controls

| Gesture | Action |
|---|---|
| Tap | Select / press |
| Long press | Menu (same as right click) |
| Drag a number sideways | Change its value |
| Double-tap a number | Type a value |
| Two fingers on the canvas | Pan and zoom |
| On-screen arrows (`x1` / `x10`) | Move by 1 or by 10 |
| `[ ]` | Full-screen canvas |
| `Obj` / `Off` / `Pos` / `Mov` | Choose what dragging moves |
| Back button | Closes whatever is on top, then returns to the mod list |

A mouse and a physical keyboard are also supported, with the original program's shortcuts.
If everything looks too big or too small, go to **IDE Settings → HUD Scale**.

## Differences from the Windows version

- *Windows Tools* (codecs, thumbnails and registry entries) does not exist on Android. **Android Tools** takes its place.
- *Run with Citra / Azahar* copies the mod to the emulator's folder and opens the emulator. It does not start the game for you.
- On small screens, the file explorer fills the whole work area instead of sitting at the bottom.
- There is no window blur.
- When you edit a base game, week and album images are saved as separate files instead of being packed back into their atlas.
- 3D mode, "Eye" and Tween Slop were rebuilt and are not identical to the original.
- Some messages added for Android are in Spanish.

---

## Building

### With GitHub Actions
Every push to `main` runs the **Crear APK** workflow. When it finishes, open it in the **Actions** tab and download **NitaStudio-APK** under *Artifacts*. It contains one APK per architecture plus a universal one.

Pushing a tag that starts with `v` also creates a release with those APKs:
```bash
git tag v1.1 && git push origin v1.1
```

### On your computer
Open the folder in Android Studio. It uses JDK 17, SDK 34, NDK `27.2.12479018`, CMake `3.22.1` and Gradle 8.7.

```
app/src/main/java/     Android window, permissions, keyboard
app/src/main/cpp/core  formats (T3X, RawTex, ADP, SNAKY), drawing, sound
app/src/main/cpp/ui    editor screens
app/src/main/assets/   Nita's Studio assets
app/ffmpeg/            prebuilt FFmpeg for each architecture
tools/                 how FFmpeg was built
```

### Using your own signing key (optional)
The project includes a public signing key so the APK can be installed and updated. Anyone who can see the repository can use it. To use your own:

```bash
keytool -genkeypair -keystore my.keystore -alias mykey -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 my.keystore
```
Then, in **Settings → Secrets and variables → Actions**, add `KEYSTORE_BASE64` (the output above), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Do not commit `my.keystore`.

If you change the key, anyone who already installed the app must uninstall it before updating.

---

## Licenses

This port is distributed under the **GPL v3** (see `LICENSE`) because it includes FFmpeg with x264 and code from tex3ds. Nita's Studio assets and images belong to their author.

| Component | License |
|---|---|
| [FFmpeg 7.1.1](https://ffmpeg.org) (with x264, LAME, Vorbis, Opus, libvpx 1.15.0, libwebp, zlib) | GPL v3 |
| [tex3ds](https://github.com/devkitPro/tex3ds) (T3X/ETC1 compression) | GPL v3 |
| [Dear ImGui 1.93.1](https://github.com/ocornut/imgui) | MIT |
| [miniaudio](https://miniaud.io), [stb_image](https://github.com/nothings/stb) | Public domain / MIT |
| [nlohmann/json 3.11.3](https://github.com/nlohmann/json) | MIT |
| rg_etc1 | zlib |
| DejaVu Sans and Open Sans fonts | Free (Bitstream Vera / OFL or Apache 2.0) |
