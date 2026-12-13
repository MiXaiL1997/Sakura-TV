# Build Sakura TV from source

[Русский](build.md)

On Windows, install JDK 11 or later, Android SDK Platform 35, and Android SDK Build Tools 35.0.0. The script looks for Java via `JAVA_HOME` or `PATH` and for the Android SDK via `ANDROID_HOME` or `ANDROID_SDK_ROOT`. [Install Android SDK components](https://developer.android.com/tools/sdkmanager).

Run the following command in PowerShell from the repository root.

```powershell
.\build.ps1
```

If the SDK is installed in a custom location, pass the directories containing `android.jar` and `aapt2.exe`.

```powershell
.\build.ps1 -Platform 'C:\Android\Sdk\platforms\android-35' -BuildTools 'C:\Android\Sdk\build-tools\35.0.0'
```

On the first build, the script creates a local signing key at `.signing/sakura-local.jks` and prompts for a password of at least six characters. For automated builds, supply the password via the `SAKURA_SIGNING_PASSWORD` environment variable. Keep the key and password out of Git history. Sign updates with the same key to install them over an existing copy while keeping its data.

The script writes the signed APK to the `build` directory and takes the version in the filename from the manifest. To install the built APK, follow the [quick start](quick-start.en.md).
