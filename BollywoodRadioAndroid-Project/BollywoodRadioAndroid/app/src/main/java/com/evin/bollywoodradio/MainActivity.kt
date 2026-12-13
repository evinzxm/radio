
package com.evin.bollywoodradio

import android.app.AlertDialog
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import org.json.JSONArray
import org.json.JSONObject

private data class Station(
    var name: String,
    var url: String,
    var favorite: Boolean = false,
    var artworkUrl: String = ""
)

class MainActivity : android.app.Activity() {

    private val bg = Color.rgb(14, 11, 23)
    private val panel = Color.rgb(29, 23, 42)
    private val purple = Color.rgb(168, 85, 247)
    private val text = Color.WHITE
    private val muted = Color.rgb(177, 164, 194)

    private val stations = mutableListOf<Station>()

    private var selected = -1
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    private lateinit var root: LinearLayout
    private lateinit var stationList: LinearLayout
    private lateinit var nowPlaying: TextView
    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var playButton: Button
    private var tvVisualizer: TvAudioVisualizer? = null

    private var favoritesOnly = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = bg
        window.navigationBarColor = bg

        loadStations()
        buildUi()
        connectController()
    }

    private fun connectController() {
        val token = SessionToken(
            this,
            ComponentName(this, RadioPlaybackService::class.java)
        )

        controllerFuture = MediaController.Builder(this, token).buildAsync()

        controllerFuture?.addListener({
            try {
                controller = controllerFuture?.get()

                controller?.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        status.text =
                            if (isPlaying) "● LIVE • PLAYING"
                            else "READY / PAUSED"

                        playButton.text =
                            if (isPlaying) "Ⅱ  PAUSE"
                            else "▶  PLAY"
                        tvVisualizer?.setPlaying(isPlaying)
                    }
                })

            } catch (_: Exception) {
                status.text = "PLAYER CONNECTION ERROR"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun buildUi() {
        val isTv = packageManager.hasSystemFeature("android.software.leanback") ||
            resources.configuration.smallestScreenWidthDp >= 900
        if (isTv) buildTvUi() else buildPhoneUi()
    }

    private fun buildTvUi() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(54), dp(30), dp(54), dp(28))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(25, 12, 39), Color.rgb(10, 9, 17), Color.rgb(5, 5, 10))
            )
        }
        root = screen
        setContentView(screen)

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandTile = textView("♫", 32f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = gradientRounded(intArrayOf(Color.rgb(235, 183, 95), Color.rgb(133, 73, 176)), 18)
            setPadding(dp(17), dp(12), dp(17), dp(12))
        }
        top.addView(brandTile)
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, 0, 0)
        }
        brand.addView(textView("BOLLYWOOD RADIO", 27f, text, true).apply { letterSpacing = .10f })
        brand.addView(textView("YOUR MUSIC. YOUR MOMENT.", 11f, Color.rgb(203, 181, 216), true).apply {
            letterSpacing = .18f
            setPadding(0, dp(4), 0, 0)
        })
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(textView("CINEMATIC SOUND • LIVE", 13f, Color.rgb(237, 202, 151), true).apply {
            background = rounded(Color.rgb(40, 27, 48), 24)
            setPadding(dp(17), dp(11), dp(17), dp(11))
        })
        screen.addView(top)

        screen.addView(textView("A world of Bollywood, playing your way.", 17f, muted, false).apply {
            setPadding(0, dp(12), 0, dp(22))
        })

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        screen.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        val leftScroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, dp(24), dp(12)) }
        leftScroll.addView(left)
        content.addView(leftScroll, LinearLayout.LayoutParams(0, -1, .46f))

        val rightScroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false; setPadding(dp(18), 0, 0, dp(12)) }
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rightScroll.addView(right)
        content.addView(rightScroll, LinearLayout.LayoutParams(0, -1, .54f))

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(30), dp(26), dp(30), dp(26))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(91, 43, 117), Color.rgb(48, 27, 62), Color.rgb(25, 19, 34))
            ).apply { cornerRadius = dp(28).toFloat(); setStroke(dp(1), Color.rgb(143, 93, 159)) }
            elevation = dp(14).toFloat()
        }
        hero.addView(textView("✦  THE SOUNDTRACK STARTS HERE", 13f, Color.rgb(244, 211, 157), true).apply {
            letterSpacing = .12f
        })
        val artwork = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(227, 171, 104), Color.rgb(130, 70, 157), Color.rgb(40, 23, 57))
            ).apply { cornerRadius = dp(22).toFloat() }
        }
        val artworkGlyph = textView("♫", 76f, Color.WHITE, true).apply { gravity = Gravity.CENTER; alpha = .96f }
        artwork.addView(artworkGlyph, FrameLayout.LayoutParams(-1, -1))
        hero.addView(artwork, LinearLayout.LayoutParams(-1, dp(170)).apply { topMargin = dp(20) })
        nowPlaying = textView("Choose your vibe", 30f, text, true).apply {
            maxLines = 2
            setPadding(0, dp(20), 0, dp(8))
        }
        hero.addView(nowPlaying)
        status = textView("●  READY WHEN YOU ARE", 13f, Color.rgb(235, 209, 244), true).apply {
            background = rounded(Color.rgb(43, 29, 53), 24)
            setPadding(dp(13), dp(9), dp(13), dp(9))
        }
        hero.addView(status)
        tvVisualizer = TvAudioVisualizer().apply { contentDescription = "Decorative audio activity animation" }
        hero.addView(tvVisualizer, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(15) })

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(20), 0, 0) }
        val previous = actionButton("⏮") { changeStation(-1) }
        playButton = actionButton("▶  PLAY") { togglePlayback() }
        val next = actionButton("⏭") { changeStation(1) }
        listOf(previous, playButton, next).forEachIndexed { i, button ->
            controls.addView(button, LinearLayout.LayoutParams(0, dp(62), if (i == 1) 1.5f else .8f).apply { marginEnd = dp(8) })
        }
        hero.addView(controls)
        hero.addView(actionButton("■  STOP PLAYBACK") {
            controller?.stop()
            status.text = "STOPPED"
            playButton.text = "▶  PLAY"
            tvVisualizer?.setPlaying(false)
        }, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(10) })
        left.addView(hero)
        hero.alpha = 0f
        hero.translationY = dp(18).toFloat()
        hero.animate().alpha(1f).translationY(0f).setDuration(550)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()

        left.addView(textView("MADE FOR THE BIG SCREEN", 13f, Color.rgb(237, 202, 151), true).apply {
            letterSpacing = .14f
            setPadding(0, dp(24), 0, dp(9))
        })
        left.addView(textView("Explore your saved stations, keep your favourites close, and add any compatible HTTP or HTTPS radio stream.", 15f, muted, false).apply {
            setLineSpacing(dp(5).toFloat(), 1f)
        })

        val section = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        section.addView(textView("YOUR STATIONS", 23f, text, true).apply { letterSpacing = .06f },
            LinearLayout.LayoutParams(0, -2, 1f))
        section.addView(actionButton(if (favoritesOnly) "♥  SHOW ALL" else "♡  FAVOURITES") {
            favoritesOnly = !favoritesOnly
            renderStations()
        }, LinearLayout.LayoutParams(-2, dp(56)))
        right.addView(section)
        search = EditText(this).apply {
            hint = "⌕  Search stations..."
            setSingleLine(true)
            textSize = 19f * tvScale()
            setTextColor(this@MainActivity.text)
            setHintTextColor(muted)
            background = rounded(Color.rgb(25, 20, 34), 18)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            isFocusable = true
            isFocusableInTouchMode = true
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderStations() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        right.addView(search, LinearLayout.LayoutParams(-1, dp(62)).apply { topMargin = dp(14) })
        stationList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, 0) }
        right.addView(stationList)
        right.addView(textView("BUILD YOUR COLLECTION", 13f, Color.rgb(237, 202, 151), true).apply {
            letterSpacing = .14f
            setPadding(0, dp(22), 0, dp(10))
        })
        right.addView(actionButton("＋  ADD RADIO STATION") { showStationDialog(null) },
            LinearLayout.LayoutParams(-1, dp(62)))
        renderStations()
        left.post { playButton.requestFocus() }
    }

    private fun buildPhoneUi() {

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(34, 18, 52), bg, Color.rgb(9, 8, 16))
            )
        }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(28))
        }

        scroll.addView(root)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val brandMark = textView("♫", 23f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = gradientRounded(
                intArrayOf(Color.rgb(190, 105, 255), Color.rgb(102, 48, 160)),
                17
            )
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        header.addView(brandMark)

        val brandInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        brandInfo.addView(textView("RADIO", 24f, text, true).apply {
            letterSpacing = 0.10f
        })
        brandInfo.addView(textView("INTERNET MUSIC  •  LIVE STREAMS", 9f, muted, true).apply {
            letterSpacing = 0.08f
            setPadding(0, dp(2), 0, 0)
        })
        header.addView(brandInfo, LinearLayout.LayoutParams(0, -2, 1f))

        header.addView(
            textView("✦  YOUR SOUND", 11f, Color.rgb(213, 180, 255), true).apply {
                background = rounded(Color.rgb(54, 34, 72), 30)
                setPadding(dp(12), dp(8), dp(12), dp(8))
            }
        )

        root.addView(header)

        root.addView(
            textView("Your stations. Your soundtrack. Anywhere.", 13f, muted, false)
                .apply {
                    setPadding(0, dp(7), 0, dp(20))
                }
        )

        val playerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(19))
            background = gradientRounded(
                intArrayOf(Color.rgb(105, 48, 150), Color.rgb(48, 30, 70), Color.rgb(23, 19, 34)),
                26
            )
            elevation = dp(10).toFloat()
        }

        playerPanel.addView(
            textView("♫   NOW PLAYING", 12f, Color.rgb(226, 190, 255), true).apply {
                letterSpacing = 0.12f
            }
        )

        nowPlaying = textView(
            "Choose your vibe",
            27f,
            text,
            true
        )

        nowPlaying.setPadding(0, dp(12), 0, dp(7))
        nowPlaying.maxLines = 2
        playerPanel.addView(nowPlaying)

        status = textView(
            "●  READY WHEN YOU ARE",
            11f,
            muted,
            false
        )

        status.background = rounded(Color.rgb(43, 31, 57), 30)
        status.setPadding(dp(10), dp(7), dp(10), dp(7))
        status.setTextColor(Color.rgb(221, 195, 246))
        playerPanel.addView(status)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(20), 0, dp(4))
        }

        val previous = actionButton("⏮ PREVIOUS") {
            changeStation(-1)
        }

        playButton = actionButton("▶ PLAY") {
            togglePlayback()
        }

        val stop = actionButton("■ STOP") {
            controller?.stop()
            status.text = "STOPPED"
            playButton.text = "▶  PLAY"
        }

        val next = actionButton("NEXT ⏭") {
            changeStation(1)
        }

        listOf(previous, playButton, stop, next).forEach {
            controls.addView(
                it,
                LinearLayout.LayoutParams(0, dp(52), 1f)
                    .apply {
                        marginEnd = dp(6)
                    }
            )
        }

        playerPanel.addView(controls)
        root.addView(playerPanel)

        val stationHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(24), 0, dp(10))
        }

        stationHeader.addView(
            textView("YOUR STATIONS", 17f, text, true).apply {
                letterSpacing = 0.08f
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        stationHeader.addView(
            actionButton(
                if (favoritesOnly) "♥ ALL" else "♡ FAVOURITES"
            ) {
                favoritesOnly = !favoritesOnly
                renderStations()
            }
        )

        root.addView(stationHeader)

        search = EditText(this).apply {
            hint = "Search your stations..."
            setSingleLine(true)
            textSize = 16f

            // FIX: Explicitly reference the activity's text colour.
            setTextColor(this@MainActivity.text)
            setHintTextColor(muted)

            background = rounded(Color.rgb(27, 23, 39), 17)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            letterSpacing = 0.02f

            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) {}

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) {
                    renderStations()
                }

                override fun afterTextChanged(
                    s: android.text.Editable?
                ) {}
            })
        }

        root.addView(
            search,
            LinearLayout.LayoutParams(-1, dp(50))
        )

        stationList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, 0)
        }

        root.addView(stationList)

        root.addView(
            textView("＋  ADD RADIO STATION", 18f, text, true)
                .apply {
                    setPadding(0, dp(24), 0, dp(10))
                }
        )

        val add = actionButton("＋ ADD STATION") {
            showStationDialog(null)
        }

        root.addView(
            add,
            LinearLayout.LayoutParams(-1, dp(54))
        )

        root.addView(
            textView(
                "Use the remote D-pad to move between controls. Press OK to activate.",
                12f,
                muted,
                false
            ).apply {
                setPadding(0, dp(18), 0, 0)
            }
        )

        renderStations()

        root.post {
            playButton.requestFocus()
        }
    }

    private fun renderStations() {
        if (!::stationList.isInitialized) return
        stationList.removeAllViews()
        val query = if (::search.isInitialized) search.text.toString().trim() else ""
        val filtered = stations.indices.filter { i ->
            val station = stations[i]
            (station.name.contains(query, true) || station.url.contains(query, true)) &&
                (!favoritesOnly || station.favorite)
        }
        if (filtered.isEmpty()) {
            stationList.addView(textView(
                if (query.isNotEmpty()) "No matching stations. Try another search." else "Your collection is empty. Add a radio stream to get started.",
                15f, muted, false
            ).apply { setPadding(dp(14), dp(24), dp(14), dp(24)) })
        }
        filtered.forEach { index ->
            val station = stations[index]
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(if (isTvLayout()) 18 else 14), dp(if (isTvLayout()) 16 else 12),
                    dp(if (isTvLayout()) 18 else 14), dp(if (isTvLayout()) 16 else 12))
                background = if (index == selected)
                    gradientRounded(intArrayOf(Color.rgb(75, 43, 91), Color.rgb(39, 27, 49)), 20)
                else rounded(Color.rgb(22, 19, 31), 20)
                isFocusable = true
                isFocusableInTouchMode = true
                setOnFocusChangeListener { v, focused ->
                    v.animate().scaleX(if (focused) 1.025f else 1f).scaleY(if (focused) 1.025f else 1f)
                        .setDuration(160).start()
                    v.background = if (focused || index == selected)
                        gradientRounded(intArrayOf(Color.rgb(91, 55, 109), Color.rgb(40, 27, 50)), 20)
                    else rounded(Color.rgb(22, 19, 31), 20)
                }
                setOnClickListener { playStation(index) }
            }
            val art = textView(if (station.favorite) "♥" else "♫",
                if (isTvLayout()) 28f else 22f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.rgb(190, 129, 91), Color.rgb(111, 62, 139))).apply {
                    cornerRadius = dp(15).toFloat()
                }
            }
            card.addView(art, LinearLayout.LayoutParams(dp(if (isTvLayout()) 66 else 52), dp(if (isTvLayout()) 66 else 52)))
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(15), 0, dp(8), 0) }
            details.addView(textView(station.name, if (isTvLayout()) 20f else 16f, text, true).apply { maxLines = 1 })
            details.addView(textView(if (index == selected) "SELECTED • " + station.url else station.url,
                if (isTvLayout()) 12f else 10f, muted, false).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(5), 0, 0)
            })
            card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            val actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            actions.addView(actionButton(if (station.favorite) "♥" else "♡") {
                station.favorite = !station.favorite
                saveStations()
                renderStations()
            }, LinearLayout.LayoutParams(dp(if (isTvLayout()) 64 else 52), dp(if (isTvLayout()) 46 else 40)))
            actions.addView(actionButton("EDIT") { showStationDialog(index) },
                LinearLayout.LayoutParams(dp(if (isTvLayout()) 64 else 52), dp(if (isTvLayout()) 42 else 36)).apply { topMargin = dp(5) })
            card.addView(actions)
            stationList.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
            card.alpha = 0f
            card.translationY = dp(9).toFloat()
            card.animate().alpha(1f).translationY(0f).setDuration(250)
                .setStartDelay(stationList.childCount.coerceAtMost(6) * 30L).start()
        }
    }

    private fun playStation(index: Int) {
        if (index !in stations.indices) return

        selected = index

        val s = stations[index]

        nowPlaying.text = s.name

        controller?.setMediaItem(
            MediaItem.Builder()
                .setUri(s.url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(s.name)
                        .setArtist("Radio")
                        .build()
                )
                .build()
        )

        controller?.prepare()
        controller?.play()

        status.text = "CONNECTING • ${s.name}"
        playButton.text = "Ⅱ  PAUSE"

        renderStations()
    }

    private fun togglePlayback() {
        val p = controller ?: return

        if (p.isPlaying) {
            p.pause()
            status.text = "PAUSED"
        } else if (p.mediaItemCount > 0) {
            p.play()
        } else if (selected in stations.indices) {
            playStation(selected)
        } else if (stations.isNotEmpty()) {
            playStation(0)
        }
    }

    private fun changeStation(direction: Int) {
        if (stations.isEmpty()) return

        val next =
            if (selected < 0) 0
            else (selected + direction + stations.size) % stations.size

        playStation(next)
    }

    private fun showStationDialog(index: Int?) {
        val editing = index != null
        val old = if (editing) stations[index!!] else null
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val name = EditText(this).apply { hint = "Station name"; setSingleLine(true); setText(old?.name ?: "") }
        val url = EditText(this).apply { hint = "HTTP/HTTPS stream URL"; setSingleLine(true); setText(old?.url ?: "") }
        val artwork = EditText(this).apply { hint = "Artwork image URL (optional)"; setSingleLine(true); setText(old?.artworkUrl ?: "") }
        box.addView(name); box.addView(url); box.addView(artwork)
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (editing) "Edit radio station" else "Add radio station")
            .setView(box).setNegativeButton("CANCEL", null)
            .setNeutralButton("TEST STREAM", null)
            .setPositiveButton(if (editing) "SAVE CHANGES" else "ADD STATION", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val stream = url.text.toString().trim()
                if (!(stream.startsWith("https://") || stream.startsWith("http://"))) {
                    Toast.makeText(this, "Enter a valid HTTP/HTTPS stream URL first", Toast.LENGTH_LONG).show()
                } else {
                    Thread {
                        var result = "Stream test could not connect"
                        try {
                            val connection = java.net.URL(stream).openConnection() as java.net.HttpURLConnection
                            connection.connectTimeout = 7000
                            connection.readTimeout = 7000
                            connection.requestMethod = "GET"
                            connection.connect()
                            result = if (connection.responseCode in 200..399)
                                "Stream endpoint responded: HTTP " + connection.responseCode
                            else "Endpoint responded with HTTP " + connection.responseCode
                            connection.disconnect()
                        } catch (e: Exception) { result = "Could not reach stream: " + (e.message ?: "network error") }
                        runOnUiThread { Toast.makeText(this, result, Toast.LENGTH_LONG).show() }
                    }.start()
                }
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val n = name.text.toString().trim()
                val u = url.text.toString().trim()
                val art = artwork.text.toString().trim()
                if (n.isBlank() || !(u.startsWith("https://") || u.startsWith("http://"))) {
                    Toast.makeText(this, "Enter a station name and valid HTTP/HTTPS URL", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                if (art.isNotBlank() && !(art.startsWith("https://") || art.startsWith("http://"))) {
                    Toast.makeText(this, "Artwork URL must use HTTP or HTTPS", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val duplicate = stations.indices.any { it != index && stations[it].url == u }
                if (duplicate) {
                    Toast.makeText(this, "This stream URL already exists", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                if (editing) {
                    val editIndex = index ?: return@setOnClickListener
                    val wasPlaying = selected == editIndex && controller?.isPlaying == true
                    stations[editIndex].name = n
                    stations[editIndex].url = u
                    stations[editIndex].artworkUrl = art
                    if (selected == editIndex) {
                        nowPlaying.text = n
                        if (wasPlaying) playStation(editIndex)
                    }
                } else {
                    stations.add(Station(n, u, artworkUrl = art))
                    selected = stations.lastIndex
                }
                saveStations()
                renderStations()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun confirmDelete(index: Int) {
        if (stations.size <= 1) {
            Toast.makeText(
                this,
                "Keep at least one station",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Delete station?")
            .setMessage("Remove ${stations[index].name}?")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("DELETE") { _, _ ->

                if (selected == index) {
                    controller?.stop()
                    selected = -1
                    nowPlaying.text = "Select a radio station"
                }

                stations.removeAt(index)

                if (selected > index) selected--

                saveStations()
                renderStations()
            }
            .show()
    }

    private fun loadStations() {
        val prefs = getSharedPreferences(
            "radio",
            Context.MODE_PRIVATE
        )

        val raw = prefs.getString("stations", null)

        if (raw != null) {
            try {
                val arr = JSONArray(raw)

                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)

                    stations.add(
                        Station(
                            o.optString("name"),
                            o.optString("url"),
                            o.optBoolean("favorite"),
                            o.optString("artworkUrl", "")
                        )
                    )
                }

            } catch (_: Exception) {
                stations.clear()
            }
        }

        if (stations.isEmpty()) {
            stations.add(
                Station(
                    "Bollywood Dance",
                    "https://drive.uber.radio/uber-app/bollywooddance/icecast.audio"
                )
            )
        }

        saveStations()
    }

    private fun saveStations() {
        val arr = JSONArray()

        stations.forEach {
            arr.put(
                JSONObject()
                    .put("name", it.name)
                    .put("url", it.url)
                    .put("favorite", it.favorite)
                    .put("artworkUrl", it.artworkUrl)
            )
        }

        getSharedPreferences("radio", Context.MODE_PRIVATE)
            .edit()
            .putString("stations", arr.toString())
            .apply()
    }

    private fun actionButton(
        label: String,
        action: () -> Unit
    ): Button = Button(this).apply {

        text = label
        textSize = if (isTvLayout()) 17f * tvScale() else 12f
        minHeight = dp(if (isTvLayout()) 56 else 48)
        minimumHeight = dp(if (isTvLayout()) 56 else 48)
        isAllCaps = false

        // FIX: Explicitly reference the activity's text colour.
        setTextColor(this@MainActivity.text)

        background = gradientRounded(
            intArrayOf(Color.rgb(157, 78, 211), Color.rgb(91, 43, 139)),
            15
        )
        elevation = dp(3).toFloat()
        letterSpacing = 0.02f

        isFocusable = true
        isFocusableInTouchMode = true

        setOnFocusChangeListener { v, focused ->
            v.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (focused) Color.rgb(137, 74, 190) else Color.rgb(104, 52, 153))
                setStroke(
                    dp(if (focused) 3 else 1),
                    if (focused) Color.rgb(244, 220, 255) else Color.rgb(112, 76, 139)
                )
            }
            v.animate().scaleX(if (focused) 1.055f else 1f)
                .scaleY(if (focused) 1.055f else 1f).setDuration(150).start()
            v.elevation = dp(if (focused) 12 else 3).toFloat()
        }

        setOnClickListener {
            action()
        }
    }

    private fun textView(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean
    ): TextView = TextView(this).apply {

        text = value
        // Android renders text as vector glyphs; larger TV typography stays crisp
        // on 4K panels and scales with the available logical display width.
        textSize = if (isTvLayout()) size * tvScale() else size
        setTextColor(color)
        includeFontPadding = false
        letterSpacing = if (isTvLayout()) 0.015f else 0f

        if (bold) {
            setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
        } else {
            setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))
        }
    }

    private fun rounded(
        color: Int,
        radius: Int
    ): GradientDrawable = GradientDrawable().apply {

        setColor(color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), Color.rgb(75, 59, 91))
    }

    private fun gradientRounded(
        colors: IntArray,
        radius: Int
    ): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        colors
    ).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), Color.rgb(112, 76, 139))
    }

    /** Animated decoration only: does not inspect or control the audio stream. */
    private inner class TvAudioVisualizer : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val levels = floatArrayOf(.24f, .42f, .68f, .38f, .82f, .55f, .31f, .72f, .46f, .9f, .4f, .62f, .28f, .76f, .48f, .34f, .66f, .43f, .8f, .3f)
        private var playing = false
        private var phase = 0f
        private var animator: ValueAnimator? = null
        init { paint.color = Color.rgb(218, 174, 255); paint.strokeWidth = dp(5).toFloat(); paint.strokeCap = Paint.Cap.ROUND }
        fun setPlaying(value: Boolean) {
            if (playing == value) return
            playing = value
            animator?.cancel()
            if (value) {
                animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 900; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                    addUpdateListener { phase = it.animatedValue as Float; invalidate() }
                    start()
                }
            } else { phase = 0f; invalidate() }
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val gap = dp(8).toFloat()
            val barWidth = (width - paddingLeft - paddingRight - gap * (levels.size - 1)) / levels.size
            val centerY = height / 2f
            for (i in levels.indices) {
                val wave = if (playing) .22f + .78f * kotlin.math.abs(kotlin.math.sin(phase * 5.5f + i * .72f)) else .16f
                val barHeight = (height * .78f * levels[i] * wave).coerceAtLeast(dp(4).toFloat())
                val x = paddingLeft + i * (barWidth + gap) + barWidth / 2f
                paint.alpha = if (playing) 235 else 105
                canvas.drawLine(x, centerY - barHeight / 2f, x, centerY + barHeight / 2f, paint)
            }
        }
        override fun onDetachedFromWindow() { animator?.cancel(); animator = null; super.onDetachedFromWindow() }
    }

    private fun isTvLayout(): Boolean =
        packageManager.hasSystemFeature("android.software.leanback") ||
            resources.configuration.smallestScreenWidthDp >= 900

    private fun tvScale(): Float {
        if (!isTvLayout()) return 1f
        val logicalWidthDp =
            resources.displayMetrics.widthPixels / resources.displayMetrics.density
        return (logicalWidthDp / 1280f).coerceIn(1f, 1.45f)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density *
            if (isTvLayout()) tvScale() else 1f).toInt()

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent?
    ): Boolean {

        when (keyCode) {

            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                togglePlayback()
                return true
            }

            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                controller?.play()
                return true
            }

            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                controller?.pause()
                return true
            }

            KeyEvent.KEYCODE_MEDIA_STOP -> {
                controller?.stop()
                status.text = "STOPPED"
                return true
            }

            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                changeStation(1)
                return true
            }

            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                changeStation(-1)
                return true
            }

            KeyEvent.KEYCODE_BACK -> {
                if (search.hasFocus()) {
                    search.clearFocus()
                    return true
                }
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        controllerFuture?.let {
            MediaController.releaseFuture(it)
        }

        controller = null

        super.onDestroy()
    }
}
