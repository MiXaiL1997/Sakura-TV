# Sakura TV

[Русский](README.md) · **English**

Sakura TV is a minimalist launcher for Android TV. Pin your favorite apps and rearrange them with your remote. Find your other apps in the app catalog, which shows TV apps by default.

[Download APK](https://github.com/MiXaiL1997/Sakura-TV/releases/latest) · [Installation](#install-on-android-tv) · [Build from source](docs/build.en.md) · [Changelog](CHANGELOG.en.md)

## Screenshots

| Home screen | App catalog |
|---|---|
| ![Clock, toolbar, and favorites over cherry blossom wallpaper](docs/screenshots/home.jpg) | ![App catalog with favorites at the top and the other apps below](docs/screenshots/catalog.jpg) |

The screenshots show demo apps.

## Features

- Up to five favorites. Press Down to open the catalog and move the favorites row to the top.
- A side menu to launch apps, manage favorites, open Android's app info screen, or request an uninstall.
- Rounded app icons and smooth tile scaling on focus.
- Appearance and favorites controls in the launcher settings.
- A clock on the left and a shared panel on the right for network status, notifications, and Sakura TV settings.
- Offline operation and Home button support on compatible firmware.

## Install on Android TV

Download the APK and open it on your TV or TV box. Use Android’s package installer to install Sakura TV from the file and launch it from the app list. [Quick start — install from an APK](docs/quick-start.en.md).

### Set Sakura TV as your default launcher

If your device lets you choose a home app, select Sakura TV in Android settings. This method works with the accessibility service turned off.

1. Open **Сакура** and select the gear icon in the upper-right corner.
2. Choose **Кнопка Home** (Home button) → **Домашнее приложение** (Home app). In the Android list, select **Сакура**. If Android opens the full list of default apps, select **Home app** first.
3. Open another app and press **Home** on the remote. The Sakura TV home screen should open.

Some devices also let you open this screen directly through **Android TV Settings → Apps → Default apps → Home app**. If your device has no home app chooser and **Home** opens Android TV Home, try the service in the next section. To restore your previous launcher, select it in Android settings.

### Home with the Sakura TV service

On compatible devices, the built-in service opens Sakura TV when Android shows the stock Android TV Home screen (`com.google.android.tvlauncher/.MainActivity`).

1. Open Sakura TV and choose the gear icon → **Кнопка Home** (Home button) → **Служба Sakura TV** (Sakura TV service). This opens Android’s **Accessibility** settings.
2. Select **Sakura TV**, turn on the service, and approve the Android prompt.
3. Open another app and press **Home** on the remote. If the service works, Sakura TV opens. The **Маршрут кнопки Home** (Home button route) field may still show the stock launcher that receives the Home action first.

To turn off redirection, disable **Sakura TV** in Accessibility settings.

#### Install with ADB for the Sakura TV service

Firmware may block the accessibility toggle when you install the APK from a file. If that happens, install the APK with ADB. [ADB instructions](docs/install-adb.en.md).

## Remote controls

| Button | Action |
|---|---|
| Arrow keys | Move between tiles and toolbar icons. Press **Down** from the favorites row on the home screen to open the catalog |
| OK | Launch the selected app or open the selected screen |
| Hold OK on an app tile | Open the app menu |
| Back | Close a menu or the catalog, or cancel reordering |

The top-right panel shows network status, notifications, and Sakura TV settings from left to right. Press OK on the network icon to open Android's connection settings. To see Android notifications, open the bell and grant notification access to the service labeled **Сакура — уведомления**.

To pin your first app, press OK on **Добавить в избранное** (Add to favorites) and select an app. To pin another, open the catalog, hold OK on the app tile, and choose **Добавить в избранное**. Pinned apps appear in the top row of the catalog, and the grid has a slim scrollbar on the right.

To reorder a favorite, hold OK on its tile and choose **Изменить порядок** (Reorder). Use the left and right arrow keys. Press OK to save the order or Back to cancel.

The catalog shows TV apps by default. Choose **Фильтр** (Filter) in the upper-right corner to include apps with a standard launcher icon. System utilities stay hidden in both modes. Google Play, YouTube, YouTube Music, Google Play Games, Netflix, and Prime Video appear if installed.

The app menu lets you launch the app, manage its favorite status, and open Android's app info screen. For apps you can uninstall, **Удалить приложение** (Uninstall app) opens Android's confirmation dialog.
