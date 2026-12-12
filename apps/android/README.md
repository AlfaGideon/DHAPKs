# DSH Mobile for Android

This APK runs the **DSH Web server on the phone itself** using Termux plus a Debian `proot` userspace. The Android app is the mobile UI; Termux hosts the Node.js runtime and DSH process. A computer is not part of the runtime path. This is not a model bundled into the APK: DSH still needs internet access and a configured LLM provider/API key.

## Install and start on the phone

1. Install Termux from [F-Droid](https://f-droid.org/packages/com.termux/) and open it once. Do not mix Termux and its add-ons from different distributors.
2. Install DSH Mobile. Tap **Set up on phone**. The app copies its setup script and opens Termux; paste the copied script and press Enter. It installs a Debian ARM64 userspace, a supported Node.js 26 runtime, and the published DSH CLI. The initial download is large and can take several minutes; keep the phone online and Termux open.
3. When setup completes, return to DSH Mobile and tap **Start local DSH**. Paste the copied command into Termux and press Enter:

   ```sh
   proot-distro login debian -- bash -lc 'dsh web --no-open'
   ```

4. DSH prints a `dsh web: http://127.0.0.1:3080/?token=...` URL. Copy the **entire** URL into DSH Mobile and tap **Connect**. Keep the DSH process running in Termux while using the app.
5. Configure a model provider and API key in DSH. Credentials are handled by DSH; the Android shell does not include a model/API service.

The bootstrap currently supports **ARM64 Android devices** and requires network access to Termux package mirrors, Debian, Node.js, and npm. The DSH runtime and workspace live inside the Debian userspace managed by Termux; access to Android shared files and long-running background execution depend on Android/Termux settings. Do not expose the local listener to other devices or the public internet.

The app also accepts an HTTPS or HTTP DSH URL from another host, but local Termux mode is the intended no-computer setup. HTTP connections require an explicit warning confirmation. Certificate validation is never bypassed.

## Build a debug APK

Requires JDK 17, Android SDK Platform 35 and Gradle 8.11.1:

```sh
cd apps/android
gradle :app:assembleDebug
```

APK output:

```text
apps/android/app/build/outputs/apk/debug/app-debug.apk
```

The **Android debug APK** GitHub Actions workflow builds the same debug APK and uploads it as `dsh-android-debug-apk`. Debug APKs are for testing, not Play Store release; a release needs a protected signing key and a separate release configuration.
