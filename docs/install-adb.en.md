# Install Sakura TV with ADB

[Русский](install-adb.md)

Use this guide if you are setting up [Home with the Sakura TV accessibility service](../README.en.md#home-with-the-sakura-tv-service). To launch Sakura TV from the app list, follow the [APK quick start](quick-start.en.md).

On **Android TV 14**, install the APK with ADB before enabling the Sakura TV service manually. Firmware may block the accessibility toggle when you install the APK from a file. Installing with ADB and then enabling the service was tested on Android TV 14. [Android Help on restricted settings](https://support.google.com/android/answer/12623953?hl=en).

## Prepare the APK and your TV

1. Download the `Sakura-TV-….apk` file from the **Assets** section of the release you want. [Sakura TV releases](https://github.com/MiXaiL1997/Sakura-TV/releases).
2. On your TV, open **Settings → System → About** and select **Build number** seven times. On some devices, **System** appears as **Device Preferences** and **Build number** appears as **Android TV OS build**. This enables **Developer options**. [Enable developer options](https://developer.android.com/studio/debug/dev-options#enable).

## From a computer with Platform-Tools

1. Download and extract Android SDK Platform-Tools. If `adb` is missing from your `PATH`, run `.\adb.exe` from the `platform-tools` folder in PowerShell. [Download Platform-Tools](https://developer.android.com/tools/releases/platform-tools).
2. Choose a connection method available under **Developer options**. For a network connection, put your computer and Android TV device on the same local network. [ADB documentation](https://developer.android.com/tools/adb).

   - **Wireless debugging with a pairing code.** Open **Pair device with pairing code**. Use the address and port shown with the code in the first command. After pairing, use the address and port from the main **Wireless debugging** screen in the second command.

     ```text
     adb pair "IP:PAIRING_PORT"
     adb connect "IP:DEBUGGING_PORT"
     ```

   - **Network debugging without a pairing code.** Enable it and run `adb connect "IP:PORT"` with your device's address and port. Use `5555` if that is the port your firmware uses.
   - **USB.** If your TV or TV box supports debugging from a computer over USB, enable **USB debugging** and plug in the cable.

3. Run `adb devices`. If your device is listed as `unauthorized`, approve the prompt on your TV and run the command again. Continue when the status reads `device`.
4. Run the command and wait for `Success`. Replace `DEVICE` with the value in the first column of `adb devices` and `PATH_TO_APK` with the path to the downloaded file. The `-r` option lets Android update an existing copy that uses the same signing key. [ADB app installation commands](https://developer.android.com/tools/adb#appinstall).

   ```text
   adb -s "DEVICE" install -r "PATH_TO_APK"
   ```

## On the TV or TV box with ADB TV

ADB TV runs on devices with **Android TV 8 or later**. [ADB TV and its system requirements](https://adbappcontrol.com/en/tv/).

1. Install **ADB TV: App Manager** on the TV. [ADB TV on Google Play](https://play.google.com/store/apps/details?id=com.cybercat.adbappcontrol.tv).
2. Open **ADB TV**, choose **Connect**, and follow the prompts. If asked, enable the debugging option specified by ADB TV under **Developer options** and approve the connection on your TV.
3. Copy the downloaded APK to the root of a USB drive and plug it into your TV or TV box. [External drive installation support](https://adbappcontrol.com/ru/tv/changelog.txt).
4. In ADB TV, choose **Install**, select the option for external storage, and choose the APK. Wait for ADB TV to confirm installation.

## After installation

Open **Сакура** from the app list and return to the instructions for [enabling the Sakura TV service](../README.en.md#home-with-the-sakura-tv-service).

If Android still blocks the service after an ADB update and you originally installed Sakura TV from a file, you may need a fresh ADB installation. Uninstalling the previous copy removes its favorites and settings.
