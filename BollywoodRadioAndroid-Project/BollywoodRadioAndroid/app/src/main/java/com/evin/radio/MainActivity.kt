package com.evin.radio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout

/**
 * RADIO — Neon Noir Android / Google TV host.
 * The complete interface is packaged locally in app/src/main/assets/index.html.
 */
class MainActivity : Activity() {
    private lateinit var webView: WebView
    private var fileChooserCallback: android.webkit.ValueCallback<Array<Uri>>? = null
    private val fileChooserRequest = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(11, 8, 18)
        window.navigationBarColor = Color.rgb(11, 8, 18)

        val isTv = packageManager.hasSystemFeature("android.software.leanback") ||
            resources.configuration.smallestScreenWidthDp >= 900
        if (isTv) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.rgb(11, 8, 18))
            isFocusable = true
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    view: WebView?,
                    callback: android.webkit.ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    fileChooserCallback?.onReceiveValue(null)
                    fileChooserCallback = callback
                    return try {
                        val intent = params?.createIntent() ?: Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        startActivityForResult(intent, fileChooserRequest)
                        true
                    } catch (_: Exception) {
                        fileChooserCallback?.onReceiveValue(null)
                        fileChooserCallback = null
                        false
                    }
                }

                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    android.util.Log.d("RADIO-WebView", "${message.message()}:${message.lineNumber()}")
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    // Keep local app navigation inside the packaged WebView.
                    return uri.scheme !in listOf("file", "https", "http", "blob", "data")
                }
            }
        }
        setContentView(webView, ViewGroup.LayoutParams(-1, -1))

        if (assetExists()) {
            webView.loadUrl("file:///android_asset/RADIO-Neon-Noir-With-67834-Stations%20(1).html")
        } else {
            showMissingAssetScreen()
        }
    }

    private fun assetExists(): Boolean = try {
        assets.open("RADIO-Neon-Noir-With-67834-Stations (1).html").close()
        true
    } catch (_: Exception) {
        false
    }

    private fun showMissingAssetScreen() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(Color.rgb(11, 8, 18))
        }
        panel.addView(TextView(this).apply {
            text = "RADIO  •  NEON NOIR"
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        panel.addView(TextView(this).apply {
            text = "The web interface is not packaged yet. Add your finished HTML file as:\n\napp/src/main/assets/index.html\n\nThen run the GitHub Actions “Build Radio APK” workflow."
            textSize = 18f
            setTextColor(Color.rgb(216, 180, 254))
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        })
        setContentView(FrameLayout(this).apply { addView(panel, FrameLayout.LayoutParams(-1, -1)) })
    }

    @Deprecated("Deprecated in Android API; required for WebView file chooser callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == fileChooserRequest) {
            val result = if (resultCode == RESULT_OK) {
                WebChromeClient.FileChooserParams.parseResult(resultCode, data)
            } else null
            fileChooserCallback?.onReceiveValue(result)
            fileChooserCallback = null
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Let WebView deliver D-pad, Enter/OK, Back and media keys to focused HTML controls.
        return if (::webView.isInitialized && webView.dispatchKeyEvent(event)) true
        else super.onKeyDown(keyCode, event)
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
            webView.destroy()
        }
        super.onDestroy()
    }
}
