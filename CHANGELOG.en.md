# New release 0.2

[Русский](CHANGELOG.md) · **English**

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
