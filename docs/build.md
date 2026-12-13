# Сборка Sakura TV из исходников

[English](build.en.md)

Для сборки на Windows понадобятся JDK 11 или новее, Android SDK Platform 35 и Android SDK Build Tools 35.0.0. Скрипт ищет Java через `JAVA_HOME` или `PATH`, а Android SDK — через `ANDROID_HOME` или `ANDROID_SDK_ROOT`. [Установка компонентов Android SDK](https://developer.android.com/tools/sdkmanager).

Из корня репозитория запустите в PowerShell следующую команду.

```powershell
.\build.ps1
```

Если SDK находится в отдельной папке, укажите каталоги с `android.jar` и `aapt2.exe` явно.

```powershell
.\build.ps1 -Platform 'C:\Android\Sdk\platforms\android-35' -BuildTools 'C:\Android\Sdk\build-tools\35.0.0'
```

При первой сборке скрипт создаёт локальный ключ `.signing/sakura-local.jks` и запрашивает пароль длиной от шести символов. Для автоматической сборки пароль можно передать в переменной окружения `SAKURA_SIGNING_PASSWORD`. Храните ключ и пароль вне истории Git. Чтобы обновление установилось поверх действующей версии с сохранением данных, используйте тот же ключ подписи.

Подписанный APK появится в папке `build`. Номер версии в имени файла берётся из манифеста. Для установки готового файла воспользуйтесь [быстрым стартом](quick-start.md).
