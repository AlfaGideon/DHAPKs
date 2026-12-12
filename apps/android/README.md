# DSH Mobile — on-device inference

This Android app runs the DSH harness **and a local model server on the phone**. The APK carries the bootstrap script and Android UI. Termux hosts Debian `proot`; Node.js runs DSH and `llama.cpp` serves a GGUF model stored on the phone. Inference requests go to `127.0.0.1`; no API key or cloud model endpoint is configured.

The first setup and model download need internet. After the model is downloaded, local inference can run offline. DSH's web/search tools still need internet when used.

The initial model is **Qwen3 4B Q4_K_M GGUF**, a compact open model and not DeepSeek-branded. On an 8 GB phone it is a reasonable starting point, but Android, DSH, the model, and context share physical memory. The prototype uses CPU, not the phone's NPU/GPU; generation may be slow and the device may heat up. Full-size DeepSeek models are not practical phone downloads.

## One-paste setup

1. Install Termux from [F-Droid](https://f-droid.org/packages/com.termux/) and open it once. Do not mix Termux and its add-ons from different distributors.
2. Install DSH Mobile, tap **Set up and start local AI**, switch to Termux, paste the **single copied command** once, and press Enter.
3. Leave Termux open while the script installs its dependencies, compiles llama.cpp, downloads the model, starts the local model server, and launches DSH. First run can take a long time and download several gigabytes. Progress and errors appear in Termux.
4. When DSH prints `dsh web: http://127.0.0.1:3080/?token=...`, copy the whole URL—including `?token=...`—into DSH Mobile and tap **Connect**. Select **Local GGUF (llama.cpp) → Qwen3 4B Q4 (on-device)** in the model picker.

The same one-paste command is idempotent: on later launches it reuses the installed runtime and downloaded model, starts both servers, and prints a fresh URL. Keep the Termux session running while you use the app. Runtime data and model weights stay inside Termux's Debian environment. The bootstrap targets ARM64 phones and binds both services to loopback; do not expose them to the public internet.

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
