# Sakura TV

[Русский](README.md) · **English**

Sakura TV is a minimalist launcher for Android TV. Pin your favorite apps and rearrange them with your remote. Find your other apps in the app catalog, which shows TV apps by default.

**Version 0.3.1 · Android TV 7.0+**

[Download the 0.3.1 APK](https://github.com/MiXaiL1997/Sakura-TV/releases/download/v0.3.1/Sakura-TV-0.3.1.apk) · [Installation](#install-on-android-tv) · [Changelog](CHANGELOG.en.md)

## Screenshots

| Home screen | App catalog |
|---|---|
| ![Clock, toolbar, and favorites over cherry blossom wallpaper](docs/screenshots/home.jpg) | ![App catalog with favorites at the top and the other apps below](docs/screenshots/catalog.jpg) |

The screenshots show demo apps in version 0.3.1.

## Features

- Up to five favorites. Press Down to open the catalog and move the favorites row to the top.
- A side menu to launch apps, manage favorites, open Android's app info screen, or request an uninstall.
- Rounded app icons, smooth tile scaling on focus, and cherry blossom wallpaper.
- A clock on the left and a shared panel on the right for network status, notifications, and Android TV settings.
- Offline operation and Home button support on compatible firmware.

## Android TV compatibility

**Sakura TV 0.3.1 requires Android TV 7.0 (API 24) or later.** Android TV 6.0 and older will reject the APK.

| Android TV version | Installation and Home button setup |
|---|---|
| 6.0 and older | Version 0.3.1 requires Android TV 7.0 or later. |
| 7.0–7.1 | Install the APK from a file if your firmware allows installation from unknown sources, or use ADB from a computer. |
| 8–12 | To install from a file, allow the app that opens the APK to install unknown apps. ADB installation depends on the debugging options available on your device. |
| 13 | Installing from a file may block the accessibility service from being enabled. Use ADB if you plan to use the service for the Home button. Google released Android 13 for TV as a developer release. |
| 14 | To use the Home button through the accessibility service, install with ADB and then enable the service manually. This setup was tested on an Android TV 14 device. |
| Newer versions | Install with ADB and test the Home button as described below. The full Home button setup was tested on Android TV 14. |

[APK installation on Android 7 and 8+](https://developer.android.com/studio/publish) · [Restricted settings on Android 13+](https://support.google.com/android/answer/12623953?hl=en) · [Android 13 for TV](https://developer.android.com/tv/release/13)

The **Home** button also depends on your device's firmware. It works if Android lets you set Sakura TV as your default home app or if the built-in service can detect when the system opens `com.google.android.tvlauncher/.MainActivity`. If your device uses a different system launcher, look for a default home app setting. You can always open Sakura TV from the app list.

## Install on Android TV

**On Android TV 14, install the APK with ADB if you plan to enable the Home button service.** Installing through a file manager or Downloader may block the accessibility service toggle. [Google Help on restricted settings](https://support.google.com/android/answer/12623953?hl=en).

### Prepare your TV or TV box

Download `Sakura-TV-0.3.1.apk` from the [0.3.1 release](https://github.com/MiXaiL1997/Sakura-TV/releases/tag/v0.3.1) or [build it from source](#build-from-source). On your TV or TV box, go to **Settings → System → About** and select **Build number** seven times. Menu labels vary by firmware. For example, **System** may be called **Device Preferences**. Debugging options will appear under **Developer options**.

### Install with ADB TV without a computer

ADB TV runs directly on devices with **Android TV 8 or later** and connects to the device's debugging service. You can transfer the APK from your phone using a web browser. [ADB TV system requirements](https://adbappcontrol.com/en/tv/).

1. Install **ADB TV: App Manager** on your TV or TV box. [ADB TV on Google Play](https://play.google.com/store/apps/details?id=com.cybercat.adbappcontrol.tv).
2. Open **ADB TV**, select **Connect**, and follow the prompts. If asked, enable the debugging option specified by ADB TV under **Developer options** and approve the connection on the TV.
3. In ADB TV, open **Install** and choose the option to install from another device on the network. Connect your phone to the same local network, open the address shown on the TV in your phone's browser, and enter the displayed code if prompted.
4. In your phone's browser, select `Sakura-TV-0.3.1.apk` and choose **Install**. Wait for ADB TV to confirm installation, then follow the Home button setup below.

### Install with ADB from a computer

1. Extract Android SDK Platform-Tools on your computer. If ADB is missing from your `PATH`, run `.\adb.exe` from the `platform-tools` folder in PowerShell and pass the full path to the APK. [Download Platform-Tools](https://developer.android.com/tools/releases/platform-tools).
2. Choose a connection method supported by your device. For network debugging, connect the computer and the Android TV device to the same local network. [ADB documentation](https://developer.android.com/tools/adb).

   - **Network debugging without a pairing code.** Enable it and run `adb connect "IP:PORT"` with your device's address and port. Use `5555` if your firmware uses the standard ADB port.
   - **Wireless debugging with a pairing code.** Open **Pair device with pairing code**. Use the port shown with the pairing code for the first command and the port on the main wireless debugging screen for the second.

     ```text
     adb pair "IP:PAIRING_PORT"
     adb connect "IP:DEBUGGING_PORT"
     ```

   - **USB.** If your device supports debugging over a USB cable, enable **USB debugging** and connect the cable.

3. Run `adb devices`. Continue when your device is listed with the status `device`. If it shows `unauthorized`, approve the prompt on the TV and run the command again.
4. Install the APK and wait for `Success`. Replace `DEVICE` with the value in the first column of `adb devices`. For a network connection, this is usually the address and port. Use the full path to the APK if it is in a different folder.

   ```text
   adb -s "DEVICE" install -r "build/Sakura-TV-0.3.1.apk"
   ```

### Set up the Home button

After installation, open Sakura TV from the app list. Select it as your default home app if your device offers that setting. The app appears as **Сакура** on your TV.

If **Home** still opens Android TV Home, go to **Settings → Accessibility → Sakura TV**, enable the service, and confirm the prompt. The service is included in the APK and responds when the system opens `com.google.android.tvlauncher/.MainActivity`. On devices with a different system launcher, Home button behavior depends on the default home app setting.

Open another app and press **Home** on the remote to test. To return to the original home screen, disable the service and select your previous home app again if needed.

### Update

Install the new APK over the current version using ADB TV or `adb install -r`. Updating with the same signing key preserves your settings. When you upgrade from 0.2, version 0.3.1 uses your first five saved favorites in their original order. Other apps can appear in the catalog according to the active filter. If you use the **Sakura TV** accessibility service for Home, check that it is still enabled after updating.

If the service toggle is still blocked after an ADB update and you originally installed Sakura TV through a file manager, you may need to uninstall it and reinstall through ADB. Uninstalling removes your favorites and settings.

## Remote controls

| Button | Action |
|---|---|
| Arrow keys | Move between tiles and toolbar icons. Press **Down** from the favorites row on the home screen to open the catalog |
| OK | Launch the selected app or open the selected screen |
| Hold OK on an app tile | Open the app menu |
| Back | Close a menu or the catalog, or cancel reordering |

The top-right panel shows network status, notifications, and system settings from left to right. Press OK on the network icon to open Android's connection settings. To see Android notifications, open the bell and grant notification access to the service labeled **Сакура — уведомления**.

To pin your first app, press OK on **Добавить в избранное** (Add to favorites) and select an app. To pin another, open the catalog, hold OK on the app tile, and choose **Добавить в избранное**. Pinned apps appear in the top row of the catalog, and the grid has a slim scrollbar on the right.

To reorder a favorite, hold OK on its tile and choose **Изменить порядок** (Reorder). Use the left and right arrow keys. Press OK to save the order or Back to cancel.

The catalog shows TV apps by default. Choose **Фильтр** (Filter) in the upper-right corner to include apps with a standard launcher icon. System utilities stay hidden in both modes. Google Play, YouTube, YouTube Music, Google Play Games, Netflix, and Prime Video appear if installed.

The app menu lets you launch the app, manage its favorite status, and open Android's app info screen. For apps you can uninstall, **Удалить приложение** (Uninstall app) opens Android's confirmation dialog.

## Build from source

On Windows, install JDK 11 or later, Android SDK Platform 35, and Build Tools 35.0.0. The script looks for the JDK in `JAVA_HOME` or `PATH` and the Android SDK in `ANDROID_HOME` or `ANDROID_SDK_ROOT`. [Install Android SDK components](https://developer.android.com/tools/sdkmanager).

```powershell
.\build.ps1
```

If the SDK is installed in a custom location, pass the directories containing `android.jar` and `aapt2.exe`.

```powershell
.\build.ps1 -Platform 'C:\Android\Sdk\platforms\android-35' -BuildTools 'C:\Android\Sdk\build-tools\35.0.0'
```

On the first build, the script creates a local signing key at `.signing/sakura-local.jks` and prompts for a password of at least six characters. For automated builds, supply the password via the `SAKURA_SIGNING_PASSWORD` environment variable. Keep the key and password outside the repository. Sign updates with the same key so they can be installed over the existing version while preserving user data.

The signed release APK is written to `build/Sakura-TV-0.3.1.apk`.

## Wallpaper

The wallpaper at `app/src/main/res/drawable-nodpi/sakura_wallpaper.png` was created with an image generator.

> Use case: photorealistic-natural. Generate a single panoramic 16:9 edge-to-edge wallpaper for an original minimal Android TV launcher. A serene Japanese garden at blue hour, flowering sakura trees with a broad canopy of dusty pink blossoms gathered mostly along the top and upper right, fading into muted dark-blue silhouettes of a forest and mist on the left. Keep the lower third very dark, uncluttered and low-contrast, suitable for foreground buttons. Architectural photographer's calm composition, very soft light, realistic detail, elegant subdued organic palette of ink navy and dusty pink. Strong scene readability in dark tones, no glare. No people, buildings, words, logos, UI or watermark. Wallpaper only.
