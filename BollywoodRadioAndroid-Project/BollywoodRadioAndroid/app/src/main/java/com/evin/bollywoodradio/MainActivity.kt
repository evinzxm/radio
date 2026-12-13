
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
    var favorite: Boolean = false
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
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(42), dp(30), dp(42), dp(30))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(34, 18, 52), Color.rgb(14, 11, 23), Color.rgb(8, 7, 14))
            )
        }
        root = screen

        val leftScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(0, 0, dp(24), dp(12))
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        leftScroll.addView(left)
        screen.addView(leftScroll, LinearLayout.LayoutParams(0, -1, 0.43f))

        val rightScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(20), 0, 0, dp(12))
        }
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        rightScroll.addView(right)
        screen.addView(rightScroll, LinearLayout.LayoutParams(0, -1, 0.57f))
        setContentView(screen)

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = textView("♫", 34f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = gradientRounded(
                intArrayOf(Color.rgb(196, 116, 255), Color.rgb(94, 42, 153)), 22
            )
            setPadding(dp(17), dp(13), dp(17), dp(13))
        }
        brandRow.addView(mark)
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, 0, 0)
        }
        brand.addView(textView("RADIO", 31f, text, true).apply { letterSpacing = 0.12f })
        brand.addView(textView("INTERNET MUSIC  •  LIVE STREAMS", 12f, muted, true).apply {
            letterSpacing = 0.08f
            setPadding(0, dp(4), 0, 0)
        })
        brandRow.addView(brand)
        left.addView(brandRow)
        left.addView(textView("Your stations. Your soundtrack. Anywhere.", 17f, muted, false).apply {
            setPadding(0, dp(18), 0, dp(28))
        })

        val playerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(28), dp(28), dp(26))
            background = gradientRounded(
                intArrayOf(Color.rgb(117, 54, 165), Color.rgb(54, 32, 77), Color.rgb(25, 19, 37)), 30
            )
            elevation = dp(12).toFloat()
        }
        playerPanel.addView(textView("♫   NOW PLAYING", 15f, Color.rgb(230, 202, 255), true).apply {
            letterSpacing = 0.12f
        })
        nowPlaying = textView("Choose your vibe", 34f, text, true).apply {
            maxLines = 2
            setPadding(0, dp(22), 0, dp(12))
        }
        playerPanel.addView(nowPlaying)
        status = textView("●  READY WHEN YOU ARE", 14f, Color.rgb(225, 202, 246), true).apply {
            background = rounded(Color.rgb(45, 31, 59), 30)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        playerPanel.addView(status)

        // Decorative native equalizer; Media3 remains responsible for all audio playback.
        tvVisualizer = TvAudioVisualizer().apply {
            contentDescription = "Audio activity animation"
        }
        playerPanel.addView(tvVisualizer, LinearLayout.LayoutParams(-1, dp(48)).apply {
            topMargin = dp(18)
        })

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(28), 0, 0)
        }
        val mainControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val previous = actionButton("⏮  PREVIOUS") { changeStation(-1) }
        playButton = actionButton("▶  PLAY") { togglePlayback() }
        val next = actionButton("NEXT  ⏭") { changeStation(1) }
        listOf(previous, playButton, next).forEach { b ->
            mainControls.addView(b, LinearLayout.LayoutParams(0, dp(66), 1f).apply {
                marginEnd = dp(9)
            })
        }
        controls.addView(mainControls)
        val stop = actionButton("■  STOP") {
            controller?.stop()
            status.text = "STOPPED"
            playButton.text = "▶  PLAY"
        }
        controls.addView(stop, LinearLayout.LayoutParams(-1, dp(58)).apply {
            topMargin = dp(12)
        })
        playerPanel.addView(controls)
        left.addView(playerPanel)
        playerPanel.alpha = 0f
        playerPanel.translationY = dp(18).toFloat()
        playerPanel.animate().alpha(1f).translationY(0f).setDuration(520)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()

        left.addView(textView("QUICK GUIDE", 14f, Color.rgb(214, 180, 245), true).apply {
            letterSpacing = 0.12f
            setPadding(0, dp(28), 0, dp(10))
        })
        left.addView(textView("Use the remote to browse stations. Press OK to play, and use the player controls to switch or stop streams.", 15f, muted, false).apply {
            setPadding(0, 0, dp(16), dp(12))
        })

        val stationHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(18))
        }
        stationHeader.addView(textView("YOUR STATIONS", 23f, text, true).apply {
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, -2, 1f))
        stationHeader.addView(actionButton(if (favoritesOnly) "♥  SHOW ALL" else "♡  FAVOURITES") {
            favoritesOnly = !favoritesOnly
            renderStations()
        }, LinearLayout.LayoutParams(-2, dp(58)))
        right.addView(stationHeader)

        search = EditText(this).apply {
            hint = "Search stations..."
            setSingleLine(true)
            textSize = 20f * tvScale()
            setTextColor(this@MainActivity.text)
            setHintTextColor(muted)
            background = rounded(Color.rgb(27, 23, 39), 17)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            isFocusable = true
            isFocusableInTouchMode = true
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    renderStations()
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        right.addView(search, LinearLayout.LayoutParams(-1, dp(64)))
        stationList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(18), 0, 0)
        }
        right.addView(stationList)
        right.addView(textView("MANAGE YOUR COLLECTION", 14f, Color.rgb(214, 180, 245), true).apply {
            letterSpacing = 0.1f
            setPadding(0, dp(24), 0, dp(12))
        })
        val add = actionButton("＋  ADD RADIO STATION") { showStationDialog(null) }
        right.addView(add, LinearLayout.LayoutParams(-1, dp(66)))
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

        val query =
            if (::search.isInitialized) search.text.toString().trim()
            else ""

        val filtered = stations.indices.filter { i ->
            val s = stations[i]

            (s.name.contains(query, true) ||
                s.url.contains(query, true)) &&
                (!favoritesOnly || s.favorite)
        }

        if (filtered.isEmpty()) {
            stationList.addView(
                textView(
                    "No stations found. Add a radio URL below.",
                    14f,
                    muted,
                    false
                ).apply {
                    setPadding(dp(12), dp(20), dp(12), dp(20))
                }
            )
        }

        filtered.forEach { index ->

            val station = stations[index]

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL

                setPadding(dp(if (isTvLayout()) 22 else 15), dp(if (isTvLayout()) 19 else 13), dp(if (isTvLayout()) 22 else 15), dp(if (isTvLayout()) 19 else 13))

                background = if (index == selected) {
                    gradientRounded(intArrayOf(Color.rgb(72, 43, 96), Color.rgb(42, 29, 57)), 19)
                } else {
                    rounded(Color.rgb(25, 21, 36), 19)
                }

                isFocusable = true
                isFocusableInTouchMode = true

                setOnFocusChangeListener { v, focused ->
                    v.animate().scaleX(if (focused) 1.035f else 1f)
                        .scaleY(if (focused) 1.035f else 1f).setDuration(150).start()
                    v.background = if (focused || index == selected) {
                        gradientRounded(intArrayOf(Color.rgb(91, 52, 119), Color.rgb(43, 29, 59)), 19)
                    } else {
                        rounded(Color.rgb(25, 21, 36), 19)
                    }

                }

                setOnClickListener {
                    playStation(index)
                }
            }

            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            titleRow.addView(
                textView(
                    if (station.favorite)
                        "♥  ${station.name}"
                    else
                        "♫  ${station.name}",
                    if (isTvLayout()) 22f else 17f,
                    text,
                    true
                ),
                LinearLayout.LayoutParams(0, -2, 1f)
            )

            titleRow.addView(
                actionButton("EDIT") {
                    showStationDialog(index)
                }
            )

            titleRow.addView(
                actionButton("DELETE") {
                    confirmDelete(index)
                }
            )

            card.addView(titleRow)

            card.addView(
                textView(
                    if (index == selected)
                        "SELECTED  •  ${station.url}"
                    else
                        station.url,
                    if (isTvLayout()) 14f else 11f,
                    muted,
                    false
                ).apply {
                    setPadding(0, dp(10), 0, 0)
                    maxLines = 2
                }
            )

            card.addView(
                actionButton(
                    if (station.favorite)
                        "♥ FAVOURITE"
                    else
                        "♡ ADD FAVOURITE"
                ) {
                    station.favorite = !station.favorite
                    saveStations()
                    renderStations()
                }.apply {
                    textSize = if (isTvLayout()) 15f else 11f
                },
                LinearLayout.LayoutParams(-2, dp(if (isTvLayout()) 54 else 40))
                    .apply {
                        topMargin = dp(8)
                    }
            )

            stationList.addView(
                card,
                LinearLayout.LayoutParams(-1, -2)
                    .apply {
                        bottomMargin = dp(10)
                    }
            )
            card.alpha = 0f
            card.translationY = dp(10).toFloat()
            card.animate().alpha(1f).translationY(0f).setDuration(260)
                .setStartDelay(stationList.childCount.coerceAtMost(6) * 35L)
                .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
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

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }

        val name = EditText(this).apply {
            hint = "Station name"
            setSingleLine(true)
            setText(old?.name ?: "")
        }

        val url = EditText(this).apply {
            hint = "https://radio-stream-url"
            setSingleLine(true)
            setText(old?.url ?: "")
        }

        box.addView(name)
        box.addView(url)

        val dialog = AlertDialog.Builder(this)
            .setTitle(
                if (editing)
                    "Edit radio station"
                else
                    "Add radio station"
            )
            .setView(box)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton(
                if (editing) "SAVE CHANGES" else "ADD STATION",
                null
            )
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {

                    val n = name.text.toString().trim()
                    val u = url.text.toString().trim()

                    if (
                        n.isBlank() ||
                        !(u.startsWith("https://") ||
                            u.startsWith("http://"))
                    ) {
                        Toast.makeText(
                            this,
                            "Enter a station name and valid HTTP/HTTPS URL",
                            Toast.LENGTH_LONG
                        ).show()

                        return@setOnClickListener
                    }

                    val duplicate = stations.indices.any {
                        it != index && stations[it].url == u
                    }

                    if (duplicate) {
                        Toast.makeText(
                            this,
                            "This stream URL already exists",
                            Toast.LENGTH_LONG
                        ).show()

                        return@setOnClickListener
                    }

                    if (editing) {

                        val editIndex = index
                            ?: return@setOnClickListener

                        val wasPlaying =
                            selected == editIndex &&
                                controller?.isPlaying == true

                        stations[editIndex].name = n
                        stations[editIndex].url = u

                        if (selected == editIndex) {
                            nowPlaying.text = n

                            if (wasPlaying) {
                                playStation(editIndex)
                            }
                        }

                    } else {
                        stations.add(Station(n, u))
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
                            o.optBoolean("favorite")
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
