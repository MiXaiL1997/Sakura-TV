# Sakura TV

[Русский](README.md) · **English**

Sakura TV is a minimalist launcher for Android TV. Pin your favorite apps and rearrange them with your remote. Find your other apps in the app catalog, which shows TV apps by default.

[Download APK](https://github.com/MiXaiL1997/Sakura-TV/releases/latest) · [Installation](#install-on-android-tv) · [Build from source](docs/build.en.md) · [Changelog](CHANGELOG.en.md)

## Screenshots

| Home screen | App catalog |
|---|---|
| ![Clock, toolbar, and favorites over cherry blossom wallpaper](docs/screenshots/home.jpg) | ![App catalog with favorites at the top and the other apps below](docs/screenshots/catalog.jpg) |

The screenshots show demo apps and an example of an active VPN indicator.

## Features

- Up to five favorites in a centered row. A plus tile provides quick access to the app picker while space is available. Press Down to open the catalog and move the favorites row to the top.
- A side menu to launch apps, manage favorites, open Android's app info screen, or request an uninstall.
- Rounded app icons, soft icon-colored gradients on home favorites, and smooth tile scaling on focus.
- Appearance and favorites controls in the launcher settings, including the option to replace an app in its existing slot.
- Smooth transitions and slim scrollbars in long catalog, menu, and notification lists.
- A clock on the left and a customizable toolbar on the right for network status, VPN status, notifications, and Sakura TV settings.
- Offline operation and Home button support on compatible firmware.

## Install on Android TV

Download the APK and open it on your TV or TV box. Use Android’s package installer to install Sakura TV from the file and launch it from the app list. [Quick start — install from an APK](docs/quick-start.en.md).

### Set Sakura TV as your default launcher

If your device lets you choose a home app, select Sakura TV in Android settings. This method works with the accessibility service turned off.

1. Open **Сакура** and select the gear icon in the upper-right corner.
2. Choose **Домашний экран** (Home screen) → **Домашнее приложение** (Home app). In the Android list, select **Сакура**. If Android opens the full list of default apps, select **Home app** first. When the Sakura TV service is enabled, the launcher explains how to turn it off and offers a shortcut to Accessibility settings before choosing a system home app.
3. Open another app and press **Home** on the remote. The Sakura TV home screen should open.

Some devices also let you open this screen directly through **Android TV Settings → Apps → Default apps → Home app**. If your device has no home app chooser and **Home** opens Android TV Home, try the service in the next section. To restore your previous launcher, select it in Android settings.

### Home with the Sakura TV service

On compatible devices, the built-in service opens Sakura TV when Android shows the stock Android TV Home screen (`com.google.android.tvlauncher/.MainActivity`).

1. Open Sakura TV and choose the gear icon → **Домашний экран** (Home screen) → **Служба Sakura TV** (Sakura TV service). This opens Android’s **Accessibility** settings.
2. Select **Sakura TV**, turn on the service, and approve the Android prompt.
3. Open another app and press **Home** on the remote. If the service works, Sakura TV opens. The **Системный лаунчер** (System launcher) field may still show the stock launcher that receives the Home action first. The service status appears on a separate row.

If Android already uses Sakura TV as its home app, the additional redirection service is unnecessary. To turn it off, disable **Sakura TV** in Accessibility settings.

#### Install with ADB for the Sakura TV service

Firmware may block the accessibility toggle when you install the APK from a file. If that happens, install the APK with ADB. [ADB instructions](docs/install-adb.en.md).

## Remote controls

| Button | Action |
|---|---|
| Arrow keys | Move between tiles and toolbar icons. Press **Down** from the favorites row on the home screen to open the catalog |
| OK | Launch the selected app or open the selected screen |
| Hold OK on an app tile | Open the app menu |
| Back | Close a menu or the catalog, or cancel reordering |

The top-right panel shows network status, active VPN status, notifications, and Sakura TV settings from left to right. Press OK on the network icon to open Android's connection settings. To see Android notifications, open the bell and grant notification access to the service labeled **Сакура — уведомления**. Open the gear menu → **Верхняя панель** (Toolbar) to hide the network, notification, or VPN icons individually. The VPN shield appears only while a VPN is active on the device and is skipped when navigating with the remote.

To pin an app, press OK on the **+** tile on the home screen or in the top row of the catalog and select an app. While picking, pinned tiles stay visible, and the remote moves focus only among apps available to pin and the filter. Focus moves to the newly pinned tile after selection. The plus tile is available while you have fewer than five favorites. You can also hold OK on a catalog tile and choose **Добавить в избранное** (Add to favorites). Pinned apps appear in the top row of the catalog, and the grid has a slim scrollbar on the right.

To reorder a favorite, hold OK on its tile and choose **Изменить порядок** (Reorder). Use the left and right arrow keys. Press OK to save the order or Back to cancel.

To replace a favorite, open the gear menu → **Избранное** (Favorites), select the app, and choose **Изменить** (Replace). The new app takes the same slot. Press Back to cancel the replacement.

The catalog shows TV apps by default. Choose **Фильтр** (Filter) in the upper-right corner to include apps with a standard launcher icon. System utilities stay hidden in both modes. Google Play, YouTube, YouTube Music, Google Play Games, Netflix, and Prime Video appear if installed.

The app menu lets you launch the app, manage its favorite status, and open Android's app info screen. For apps you can uninstall, **Удалить приложение** (Uninstall app) opens Android's confirmation dialog.
