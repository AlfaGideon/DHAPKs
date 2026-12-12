# DSH Mobile — on-device inference

The Android app has a built-in **model downloader**. It saves the GGUF model into the phone's shared `Download/DSHModels` folder. Termux/Debian hosts the DSH and `llama.cpp` processes, which read that file locally; Termux does not download model weights. Inference requests go to `127.0.0.1`, with no cloud model API or API key configured.

The initial APK/runtime/model setup needs internet. Once the model is downloaded, inference can run offline. DSH web/search tools still need internet when used.

The first model is **Qwen3 4B Q4_K_M GGUF**, a compact open model and not DeepSeek-branded. On an 8 GB phone it is a starting point, but Android, DSH, the model, and context share physical memory. The prototype uses CPU, not the phone's NPU/GPU; generation may be slow and the device may heat up. Full-size DeepSeek models are not practical phone downloads.

## Install and start

1. Install Termux from [F-Droid](https://f-droid.org/packages/com.termux/) and open it once. Do not mix Termux and its add-ons from different distributors.
2. In DSH Mobile, tap **Download model in this app**. Android's download service fetches the multi-gigabyte GGUF directly into `Download/DSHModels/` and shows progress in the APK.
3. Tap **Set up and start local AI**. The app copies one single-line command and opens Termux. Paste it once and press Enter. On first run, allow Termux access to shared storage; the script installs Debian/Node.js/DSH, builds `llama.cpp`, finds the already-downloaded model, and starts both local servers.
4. When Termux prints **COPY THIS COMPLETE URL INTO DSH MOBILE**, copy that token URL back into the address field in the app and tap **Connect**. Select **Local GGUF (llama.cpp) → Qwen3 4B Q4 (on-device)** in the DSH model picker.

The setup command can be run again later: it reuses the installed runtime and APK-downloaded model, then restarts the local services and prints a fresh URL. Keep Termux open while using DSH. The model file is in shared Downloads so both Android's downloader and Termux can access it; the first Termux launch asks Android to grant shared-storage access. The bootstrap targets ARM64 phones and binds services to loopback; do not expose them to the public internet.

The app can still connect to an external DSH URL if desired. HTTP connections require an explicit warning confirmation; certificate errors are never bypassed.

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

The **Android debug APK** GitHub Actions workflow builds the APK and uploads it as `dsh-android-debug-apk`. Debug APKs are for testing, not Play Store release; release signing needs a protected key and separate configuration.
