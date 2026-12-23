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

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    // Apply lightweight rendering and visualizer safeguards to the packaged UI.
                    view?.evaluateJavascript("""
                        (function () {
                          if (window.__radioPerformancePatchApplied) return;
                          window.__radioPerformancePatchApplied = true;

                          // The original visualizer schedules its next frame before checking
                          // whether playback is paused. Stop that loop while audio is paused
                          // and cap active visual updates to approximately 30 FPS.
                          var nativeRAF = window.requestAnimationFrame.bind(window);
                          var lastVisualFrame = 0;
                          window.requestAnimationFrame = function (callback) {
                            var audio = document.getElementById('audio');
                            if (audio && audio.paused) return 0;
                            return nativeRAF(function (timestamp) {
                              if (timestamp - lastVisualFrame >= 33) {
                                lastVisualFrame = timestamp;
                                callback(timestamp);
                              } else {
                                window.requestAnimationFrame(callback);
                              }
                            });
                          };

                          // Use a smaller FFT window for lower-cost audio analysis.
                          try {
                            var fftDescriptor = Object.getOwnPropertyDescriptor(
                              AnalyserNode.prototype, 'fftSize'
                            );
                            if (fftDescriptor && fftDescriptor.get && fftDescriptor.set) {
                              Object.defineProperty(AnalyserNode.prototype, 'fftSize', {
                                configurable: true,
                                get: function () { return fftDescriptor.get.call(this); },
                                set: function (value) {
                                  fftDescriptor.set.call(this, Math.min(value, 1024));
                                }
                              });
                            }
                          } catch (e) {}

                          // Reduce the visualizer workload from 40 bars to 24.
                          try {
                            if (Array.isArray(bars) && bars.length > 24) bars.length = 24;
                            if (Array.isArray(barLevels) && barLevels.length > 24) barLevels.length = 24;
                          } catch (e) {}

                          // Defer artwork loading and reduce expensive always-on visual effects.
                          var style = document.createElement('style');
                          style.textContent = [
                            '.disc{animation:none!important}',\n                            '.visual i:nth-child(n+25){display:none!important}',
                            '.player:before{display:none!important;filter:none!important}',
                            '.player,.collection,.dialog{box-shadow:0 8px 28px #0008!important}',
                            '.logo,.station-art{box-shadow:none!important}',
                            '.visual i,.visual.beat i{box-shadow:none!important;transition:opacity .12s linear}',
                            '.bottom,.modal{backdrop-filter:none!important;-webkit-backdrop-filter:none!important}',
                            '.station{transition:border-color .12s,background .12s!important}',
                            '.station:hover,.station.active{transform:none!important;box-shadow:none!important}',
                            '.btn{transition:background-color .12s,border-color .12s!important}',
                            '.btn:hover,.btn:focus-visible{transform:none!important;filter:none!important}'
                          ].join('');
                          (document.head || document.documentElement).appendChild(style);

                          function optimizeImages(root) {
                            if (!root || !root.querySelectorAll) return;
                            root.querySelectorAll('img').forEach(function (img) {
                              img.loading = 'lazy';
                              img.decoding = 'async';
                            });
                          }
                          optimizeImages(document);
                          new MutationObserver(function (records) {
                            records.forEach(function (record) {
                              record.addedNodes.forEach(function (node) {
                                if (node.nodeType === 1) {
                                  if (node.tagName === 'IMG') {
                                    node.loading = 'lazy';
                                    node.decoding = 'async';
                                  }
                                  optimizeImages(node);
                                }
                              });
                            });

                          }).observe(document.documentElement, {childList:true,subtree:true});

                          // Categorize the bundled station catalogue after the saved library loads.
                          // Only bundled stations still marked Other are changed; stream URLs,
                          // artwork, favourites and user-added stations are left intact.
                          var categoryNames = [
                            'Bollywood / Hindi','Malayalam','Tamil','Telugu','Kannada','Punjabi',
                            'English / Pop','Rock / Metal','Electronic / Dance','Jazz / Blues',
                            'Classical / Instrumental','Country','News / Talk','Sports',
                            'Religious / Devotional','Podcasts','Other'
                          ];
                          function classifyStation(station) {
                            var value = ((station.name || '') + ' ' + (station.url || '')).toLowerCase();
                            var has = function (words) { return words.some(function (w) { return value.indexOf(w) !== -1; }); };
                            if (has(['malayalam','malayali','kerala','keralam','മലയാളം'])) return 'Malayalam';
                            if (has(['tamil','தமிழ்'])) return 'Tamil';
                            if (has(['telugu','తెలుగు'])) return 'Telugu';
                            if (has(['kannada','ಕನ್ನಡ'])) return 'Kannada';
                            if (has(['punjabi','panjabi','ਪੰਜਾਬੀ'])) return 'Punjabi';
                            if (has(['bollywood','hindi','हिन्दी','हिंदी','desi'])) return 'Bollywood / Hindi';
                            if (has(['podcast','podcasts'])) return 'Podcasts';
                            if (has(['sports','sport','football','soccer','cricket','basketball','espn','fifa'])) return 'Sports';
                            if (has(['news','headline','current affairs','breaking news','talk radio','talkradio'])) return 'News / Talk';
                            if (has(['christian','gospel','worship','church','quran','islam','muslim','bible','devotional','bhajan','mantra'])) return 'Religious / Devotional';
                            if (has(['classical','symphony','orchestra','instrumental','piano','baroque','opera'])) return 'Classical / Instrumental';
                            if (has(['jazz','blues','smooth jazz','bebop'])) return 'Jazz / Blues';
                            if (has(['country music','country radio','bluegrass','nashville'])) return 'Country';
                            if (has(['rock','metal','punk','hardcore','grunge','alternative rock'])) return 'Rock / Metal';
                            if (has(['edm','electronic','dance','house','techno','trance','disco','rave'])) return 'Electronic / Dance';
                            if (has(['pop','top 40','hits','chart'])) return 'English / Pop';
                            return 'Other';
                          }
                          var categoryPasses = 0;
                          var categoryTimer = window.setInterval(function () {
                            categoryPasses++;
                            try {
                              if (!Array.isArray(stations) || !Array.isArray(builtInStations) ||
                                  typeof render !== 'function') {
                                if (categoryPasses > 40) window.clearInterval(categoryTimer);
                                return;
                              }
                              var count = document.getElementById('stationCount');
                              if (!count || count.textContent.trim() !== stations.length + ' stations') {
                                if (categoryPasses > 40) window.clearInterval(categoryTimer);
                                return;
                              }
                              var byUrl = new Map(builtInStations.map(function (s) { return [s.url, s]; }));
                              var changed = 0;
                              stations.forEach(function (station) {
                                if (!station || !byUrl.has(station.url) || (station.category && station.category !== 'Other')) return;
                                var category = classifyStation(station);
                                if (category !== 'Other') {
                                  station.category = category;
                                  changed++;
                                }
                              });
                              ['categoryFilter','category'].forEach(function (id) {
                                var select = document.getElementById(id);
                                if (!select) return;
                                var first = select.options[0];
                                select.innerHTML = '';
                                if (id === 'categoryFilter') {
                                  var all = document.createElement('option');
                                  all.value = ''; all.textContent = 'ALL CATEGORIES'; select.appendChild(all);
                                }
                                categoryNames.forEach(function (name) {
                                  var option = document.createElement('option');
                                  option.value = name; option.textContent = name; select.appendChild(option);
                                });
                                if (id === 'category' && first && first.value && categoryNames.indexOf(first.value) >= 0) select.value = first.value;
                              });
                              if (changed > 0 && typeof persist === 'function') persist();
                              render();
                              window.clearInterval(categoryTimer);
                            } catch (e) {
                              if (categoryPasses > 40) window.clearInterval(categoryTimer);
                            }
                          }, 500);
                        })();
                    """.trimIndent(), null)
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
