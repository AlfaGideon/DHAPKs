# DSH Mobile — on-device inference

This Android app is intended to run the DSH harness **and a local model server on the phone**. The APK supplies the Android UI and Termux bootstrap scripts. Termux hosts a Debian `proot` userspace, where Node.js runs DSH and `llama.cpp` runs inference against a GGUF model stored on the phone. Prompt/completion traffic goes to `127.0.0.1`; no model API key or cloud inference endpoint is required.

The initial setup and model download need internet. After the GGUF finishes downloading, local chat inference can run offline. DSH web/search and other network tools naturally need internet when used.

The first-run default is **Qwen3 4B Q4_K_M GGUF**. It is a compact open model, not DeepSeek-branded. On an 8 GB phone this is a reasonable starting point, but Android, DSH, the model, and its context all share physical memory. The server is CPU-only in this prototype; expect slower generation and heat than a cloud service. A full-size DeepSeek model is not a practical phone download.

## Install and start on the phone

1. Install Termux from [F-Droid](https://f-droid.org/packages/com.termux/) and open it once. Do not mix Termux and its add-ons from different distributors.
2. Install DSH Mobile. Tap **Set up on phone**, switch to Termux, paste the copied script, and press Enter. It installs a Debian ARM64 userspace, a supported Node.js 26 runtime, the published DSH CLI, and builds the `llama.cpp` server. Keep the phone online and cool; this setup can take a while and needs free storage.
3. Tap **Download and start local model**, paste the copied script into Termux, and wait for the model download. It downloads the GGUF once to the Debian user's model directory and starts `llama-server` on `127.0.0.1:8081`. Keep this Termux session open.
4. Open a **second Termux session** (Termux side drawer → New session). In DSH Mobile tap **Start local DSH**, paste the command, and run it. This starts DSH on `127.0.0.1:3080` with a preconfigured OpenAI-compatible local provider.
5. Copy the **complete** `dsh web: http://127.0.0.1:3080/?token=...` URL from Termux into DSH Mobile and tap **Connect**. In the model picker, choose **Local GGUF (llama.cpp) → Qwen3 4B Q4 (on-device)**.

The bootstrap currently targets ARM64 Android phones. It compiles llama.cpp for CPU in Debian `proot`; it does not use a phone NPU/GPU. The APK does not bundle the multi-gigabyte model weights. The model file, DSH data, and workspace stay in Termux's Debian environment. Android may stop background work, so do not close the Termux sessions while chatting. Keep the local listeners bound to loopback; do not expose them to the public internet.

The app can still connect to an external DSH URL, but that is optional. HTTP connections require an explicit warning confirmation; certificate errors are never bypassed.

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

The **Android debug APK** GitHub Actions workflow builds the same APK and uploads it as `dsh-android-debug-apk`. Debug APKs are for testing, not Play Store release; a release needs a protected signing key and a separate release configuration.
