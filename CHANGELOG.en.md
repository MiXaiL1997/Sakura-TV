# Changelog

[Русский](CHANGELOG.md) · **English**

## 0.4.2

- Added soft gradients to favorite tiles on the home screen, with a color derived from each app icon.
- Fixed focus restoration when pressing Down from the catalog's favorites row and immediately pressing Up.
- During app selection, pinned tiles stay visible while navigation is limited to apps available to pin and the filter.
- Added guidance in Home screen settings for choosing a home app while the Sakura TV service is enabled, with a shortcut to Android Accessibility settings. If Android already uses Sakura TV as its home app, the settings explain that the service is unnecessary.
- Added Toolbar settings with independent switches for network status, notifications, and VPN status. Choices are saved across restarts.
- Added an active VPN indicator. The shield automatically disappears when VPN disconnects, including when its app is force-stopped, while retaining the current focus.

## 0.4.1

- Added a large plus tile on the home screen and in the catalog. The favorites row is centered, the plus tile moves right as apps are pinned, and disappears when all five slots are filled.
- Added an All apps hint below the arrow on the home screen.
- Added an option to replace a favorite while keeping its slot. Removed the counter and hid the add-app option when Favorites is full.
- Fixed focus restoration after confirming or canceling a reorder from Favorites settings. If a pinned app becomes unavailable, its action menu returns to the nearest available item in the favorites list.
- Renamed the Home button section to Home screen. The system launcher and service status are displayed separately, and the home app picker is disabled while the Sakura TV service is enabled.
- Added slim scrollbars to overflowing side menus and notification lists.
- Fixed network status updates in the open settings menu while retaining focus.
- Sped up catalog opening and closing transitions and tile animations when pinning or unpinning apps.

## 0.4

- Added a Sakura TV settings menu with a shortcut to Android TV settings.
- Updated the side panels with margins around the screen edges, a divider below the title, and icons next to menu items.
- Added wallpaper, dimming, and highlight color controls. The highlight color can follow the wallpaper or be set manually.
- Added options to pin, unpin, and reorder apps in Favorites settings.

## 0.3.1

- App icons in Favorites and the app catalog now use the same corner radius as their tiles.

## 0.3

- Press Down from the favorites row to open the catalog. Favorites move onto the panel at the top, and the other apps appear from below. Press Back to return to the home screen.
- Pin up to five favorites. On first launch, **Добавить в избранное** (Add to favorites) opens a list where you can select your first app. Upgrading from 0.2 displays the first five saved favorites in their original order.
- Hold OK to open an app's side menu in either the favorites row or the catalog. Choose **Изменить порядок** (Reorder) on a favorite. Arrows next to the tile indicate which way it can move.
- When you pin or unpin an app, its tile moves smoothly between the catalog and the favorites row, and nearby tiles slide into position. A focused tile scales up smoothly and holds its size until focus moves.
- The home screen has a clock at the upper left and a shared panel at the upper right for network status, notifications, and system settings.

The minimum supported version is **Android TV 7.0 (API 24)**. The in-place update from 0.2 using ADB was tested on Android TV 14. [Installation guide](README.en.md#install-on-android-tv).

## 0.2

- The home screen has a top bar with four icon-only buttons. From right to left, they open the app catalog, system settings, notifications, and network settings. The Favorites heading has been removed.
- The network icon shows Wi-Fi, Ethernet, or whether internet access is unavailable. Press OK to open Android's network settings.
- The bell opens a side panel with Android notifications. After notification access is granted, the list updates as notifications appear or are removed. Press OK to open the selected notification's action.
- The app catalog scrolls smoothly up or down when you navigate beyond the visible rows.
- The accessibility service for the Home button is now called **Sakura TV**.

The minimum supported version is **Android TV 7.0 (API 24)**. Updating the previous build with ADB, launching Sakura TV with the Home button, and displaying notifications after granting access were tested on Android TV 14. [Installation guide](README.en.md#install-on-android-tv).

## 0.1

The first public release of Sakura TV, a minimalist launcher for Android TV.

- The home screen features cherry blossom wallpaper and a favorites grid. There are five tiles per row. Scroll down to see more favorites.
- Hold OK on a favorite to move it. Use the arrow keys to change its position, press OK to save, or press Back to cancel.
- The app catalog shows TV apps by default. Use the filter to include mobile apps. Firmware utilities stay hidden.
- Hold OK on an app in the catalog to open its side menu. From there you can launch the app, add it to or remove it from favorites, open Android's app info screen, or request an uninstall. Android asks for confirmation before uninstalling.
- The focused tile gently grows and pulses. The catalog slides down from the top and slides back up at the same speed. App menus and the filter slide in from the right. Long lists have a slim scrollbar.
- The included accessibility service, labeled **Сакура — кнопка Home**, helps the Home button open Sakura TV on devices with a supported system launcher.

The minimum supported version is **Android TV 7.0 (API 24)**. The Home button was tested on Android TV 14 after installation via ADB and manual activation of the accessibility service. [Installation guide](README.en.md#install-on-android-tv).
