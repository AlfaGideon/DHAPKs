package ai.deepseek.dsh.mobile

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.database.Cursor
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.util.TypedValue
import android.view.WindowManager
import android.net.http.SslError

/** Android UI for local model management and the DSH Web client. */
class MainActivity : Activity() {
    private lateinit var address: EditText
    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var emptyState: TextView
    private lateinit var connectButton: Button
    private lateinit var modelStatus: TextView
    private lateinit var modelDownloadButton: Button
    private val uiHandler = Handler(Looper.getMainLooper())
    private var modelDownloadId = -1L
    private var modelReady = false
    private var modelDownloadActive = false
    private val modelDownloadManager: DownloadManager by lazy {
        getSystemService(DOWNLOAD_SERVICE) as DownloadManager
    }
    private val modelPoll = object : Runnable {
        override fun run() {
            refreshModelDownloadStatus()
            if (modelDownloadActive) uiHandler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(247, 248, 250)
        window.navigationBarColor = Color.rgb(247, 248, 250)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(247, 248, 250))
        }
        val brand = TextView(this).apply {
            text = "DSH  /  MOBILE"
            setTextColor(Color.rgb(34, 43, 61))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
        }
        root.addView(brand, LinearLayout.LayoutParams(-1, dp(42)))

        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), dp(10))
        }
        address = EditText(this).apply {
            hint = "http://127.0.0.1:3080/?token=..."
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.rgb(38, 45, 57))
            setHintTextColor(Color.rgb(133, 141, 155))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(Color.WHITE, dp(10), Color.rgb(224, 228, 235))
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            marginEnd = dp(8)
        })
        connectButton = Button(this).apply {
            text = "Connect"
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(75, 107, 251), dp(10))
            minWidth = dp(84)
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { connect() }
        }
        addressRow.addView(connectButton, LinearLayout.LayoutParams(-2, dp(46)))
        root.addView(addressRow)

        val modelCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(Color.WHITE, dp(12), Color.rgb(224, 228, 235))
        }
        val modelHeading = TextView(this).apply {
            text = "ON-DEVICE MODEL · QWEN3 4B Q4"
            setTextColor(Color.rgb(34, 43, 61))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }
        modelCard.addView(modelHeading)
        modelStatus = TextView(this).apply {
            text = "Model not downloaded · several GB"
            setTextColor(Color.rgb(91, 101, 120))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(4), 0, dp(4))
        }
        modelCard.addView(modelStatus)
        modelDownloadButton = Button(this).apply {
            text = "Download model in this app"
            isAllCaps = false
            textSize = 13f
            setOnClickListener { confirmModelDownload() }
        }
        modelCard.addView(modelDownloadButton, LinearLayout.LayoutParams(-1, dp(42)))
        root.addView(modelCard, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(14), 0, dp(14), dp(8))
        })

        val startLocalButton = Button(this).apply {
            text = "Set up and start local AI"
            isAllCaps = false
            textSize = 14f
            setOnClickListener { copyOneShotCommandAndOpenTermux() }
        }
        root.addView(startLocalButton, LinearLayout.LayoutParams(-1, dp(48)).apply {
            setMargins(dp(14), 0, dp(14), dp(8))
        })

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, dp(2)))

        val content = FrameLayoutCompat(this)
        emptyState = TextView(this).apply {
            text = "Local AI on this phone\n\nDownload the model here in the APK first. Then tap Set up and start local AI, paste its one command into Termux, and let it finish. It installs the runtime, starts both local servers, and prints the URL to copy here."
            setTextColor(Color.rgb(91, 101, 120))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setPadding(dp(34), dp(24), dp(34), dp(24))
            setLineSpacing(dp(5).toFloat(), 1f)
        }
        content.addView(emptyState, ViewGroup.LayoutParams(-1, -1))

        webView = WebView(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.rgb(247, 248, 250))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    this@MainActivity.progress.visibility = View.VISIBLE
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    this@MainActivity.progress.visibility = View.GONE
                    this@MainActivity.emptyState.visibility = View.GONE
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    // Never bypass certificate errors, even on a user-entered server.
                    handler?.cancel()
                    this@MainActivity.progress.visibility = View.GONE
                    showMessage("Secure connection failed. Check the server certificate or use a trusted network.")
                }

                override fun onReceivedError(
                    view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        this@MainActivity.progress.visibility = View.GONE
                        showMessage("Could not reach the server. Check its address, network access, and that DSH is running.")
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return true
                    if (uri.scheme == "https" || uri.scheme == "http") return false
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                        true
                    } catch (_: Exception) {
                        true
                    }
                }
            }
        }
        content.addView(webView, ViewGroup.LayoutParams(-1, -1))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        modelDownloadId = getPreferences(MODE_PRIVATE).getLong(PREF_MODEL_DOWNLOAD_ID, -1L)
        refreshModelDownloadStatus()
        if (modelDownloadActive) uiHandler.postDelayed(modelPoll, 1000L)

        val savedAddress = getPreferences(MODE_PRIVATE).getString(PREF_ADDRESS, null)
        if (!savedAddress.isNullOrBlank()) {
            address.setText(savedAddress)
            address.post { connect() }
        }
        address.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                connect()
                true
            } else false
        }
    }

    override fun onResume() {
        super.onResume()
        if (::modelStatus.isInitialized && modelDownloadId > 0) {
            refreshModelDownloadStatus()
            if (modelDownloadActive) {
                uiHandler.removeCallbacks(modelPoll)
                uiHandler.postDelayed(modelPoll, 1000L)
            }
        }
    }

    private fun confirmModelDownload() {
        AlertDialog.Builder(this)
            .setTitle("Download Qwen3 4B Q4 model?")
            .setMessage("The GGUF model is several gigabytes. The APK downloads it directly into the phone's Downloads/DSHModels folder for the local runner.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Download") { _, _ -> enqueueModelDownload() }
            .show()
    }

    private fun enqueueModelDownload() {
        if (modelDownloadId > 0) modelDownloadManager.remove(modelDownloadId)
        val request = DownloadManager.Request(Uri.parse(MODEL_URL))
            .setTitle("Qwen3 4B Q4 local model")
            .setDescription("Downloading model for on-device inference")
            .setMimeType("application/octet-stream")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS,
                MODEL_RELATIVE_PATH,
            )
        modelDownloadId = modelDownloadManager.enqueue(request)
        getPreferences(MODE_PRIVATE).edit().putLong(PREF_MODEL_DOWNLOAD_ID, modelDownloadId).apply()
        modelReady = false
        modelDownloadActive = true
        refreshModelDownloadStatus()
        uiHandler.removeCallbacks(modelPoll)
        uiHandler.postDelayed(modelPoll, 1000L)
    }

    private fun refreshModelDownloadStatus() {
        if (!::modelStatus.isInitialized) return
        if (modelDownloadId <= 0) {
            modelReady = false
            modelDownloadActive = false
            modelStatus.text = "Not downloaded · several GB"
            modelDownloadButton.text = "Download model in this app"
            modelDownloadButton.isEnabled = true
            return
        }
        val cursor: Cursor? = modelDownloadManager.query(DownloadManager.Query().setFilterById(modelDownloadId))
        if (cursor == null) return
        cursor.use { result ->
            if (!result.moveToFirst()) {
                modelDownloadId = -1L
                getPreferences(MODE_PRIVATE).edit().remove(PREF_MODEL_DOWNLOAD_ID).apply()
                modelReady = false
                modelDownloadActive = false
                modelStatus.text = "Not downloaded · several GB"
                modelDownloadButton.text = "Download model in this app"
                modelDownloadButton.isEnabled = true
                return
            }
            val status = result.getInt(result.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    modelReady = true
                    modelDownloadActive = false
                    modelStatus.text = "Downloaded · stored on this phone"
                    modelDownloadButton.text = "Model ready"
                    modelDownloadButton.isEnabled = false
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = result.getInt(result.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    modelReady = false
                    modelDownloadActive = false
                    modelStatus.text = "Download failed ($reason) · tap to retry"
                    modelDownloadButton.text = "Retry download"
                    modelDownloadButton.isEnabled = true
                }
                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_RUNNING,
                DownloadManager.STATUS_PAUSED -> {
                    modelReady = false
                    modelDownloadActive = true
                    val downloaded = result.getLong(result.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = result.getLong(result.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val percent = if (total > 0) ((downloaded * 100) / total).toInt() else 0
                    modelStatus.text = if (total > 0) "Downloading model · $percent%" else "Preparing model download…"
                    modelDownloadButton.text = "Downloading…"
                    modelDownloadButton.isEnabled = false
                }
                else -> {
                    modelReady = false
                    modelDownloadActive = false
                    modelStatus.text = "Model not downloaded · several GB"
                    modelDownloadButton.text = "Download model in this app"
                    modelDownloadButton.isEnabled = true
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun connect() {
        val raw = address.text.toString().trim()
        val candidate = if (raw.contains("://")) raw else "http://$raw"
        val uri = try { Uri.parse(candidate) } catch (_: Exception) { null }
        if (uri == null || (uri.scheme != "http" && uri.scheme != "https") ||
            uri.host.isNullOrBlank() || uri.userInfo != null) {
            address.error = "Enter a valid http:// or https:// server address"
            return
        }
        val normalized = uri.buildUpon().fragment(null).build().toString().trimEnd('/')
        address.setText(normalized)
        address.error = null
        if (uri.scheme == "http") {
            AlertDialog.Builder(this)
                .setTitle("Unencrypted connection")
                .setMessage("HTTP does not encrypt traffic. Continue only on a network you trust.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Connect anyway") { _, _ -> loadServer(normalized) }
                .show()
        } else {
            loadServer(normalized)
        }
    }

    private fun loadServer(url: String) {
        getPreferences(MODE_PRIVATE).edit().putString(PREF_ADDRESS, url).apply()
        hideKeyboard()
        webView.setVisibility(View.VISIBLE)
        emptyState.setVisibility(View.GONE)
        progress.setVisibility(View.VISIBLE)
        webView.loadUrl(url)
    }

    private fun copyOneShotCommandAndOpenTermux() {
        if (!modelReady) {
            showMessage("Download the local model in this app before starting DSH.")
            return
        }
        val script = assets.open("termux/one-shot-local-ai.sh").bufferedReader().use { it.readText() }
        val encoded = Base64.encodeToString(script.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val command = "printf '%s' '$encoded' | base64 -d | bash"
        copyAndOpenTermux(command, "One-command local AI setup")
    }

    private fun copyAndOpenTermux(text: String, clipLabel: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, text))
        val launch = packageManager.getLaunchIntentForPackage("com.termux")
        if (launch == null) {
            AlertDialog.Builder(this)
                .setTitle("Install Termux first")
                .setMessage("This local mode runs DSH on your phone through Termux and a Debian userspace. Install Termux, open it once, then return here and tap again.")
                .setNegativeButton("Not now", null)
                .setPositiveButton("Get Termux") { _, _ ->
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/com.termux/")))
                }
                .show()
            return
        }
        startActivity(launch)
        Toast.makeText(this, "$clipLabel copied. Paste it into Termux.", Toast.LENGTH_LONG).show()
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun hideKeyboard() {
        val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        manager.hideSoftInputFromWindow(address.windowToken, 0)
        address.clearFocus()
    }

    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(modelPoll)
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    companion object {
        private const val PREF_ADDRESS = "dsh_server_address"
        private const val PREF_MODEL_DOWNLOAD_ID = "qwen3_4b_download_id"
        private const val MODEL_URL = "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf"
        private const val MODEL_RELATIVE_PATH = "DSHModels/Qwen3-4B-Q4_K_M.gguf"
    }
}

/** Simple frame container to keep this prototype free of AndroidX dependencies. */
private class FrameLayoutCompat(context: Context) : android.widget.FrameLayout(context)
