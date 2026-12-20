package com.quearn.ads

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.quearn.ads.internal.Ad
import com.quearn.ads.internal.AdChip
import com.quearn.ads.internal.AspectFrame
import com.quearn.ads.internal.Burst
import com.quearn.ads.internal.Clicks
import com.quearn.ads.internal.CloseRing
import com.quearn.ads.internal.CtaButton
import com.quearn.ads.internal.Events
import com.quearn.ads.internal.FullScreen
import com.quearn.ads.internal.Images
import com.quearn.ads.internal.Loader
import com.quearn.ads.internal.Net
import com.quearn.ads.internal.Sdk
import com.quearn.ads.internal.Session
import com.quearn.ads.internal.SoundButton
import com.quearn.ads.internal.Ui
import com.quearn.ads.internal.Visibility
import com.quearn.ads.internal.dp
import com.quearn.ads.internal.dpf
import kotlin.math.ceil

/**
 * The full-screen player for interstitial and rewarded ads (picture, animated picture or video). The SDK starts it;
 * apps never do. Interstitials can be closed after 5 seconds. A rewarded ad shows its reward only after the server has
 * confirmed it, and leaving early asks first and gives nothing.
 */
class QuearnAdActivity : Activity() {
    private var session: Session? = null
    private var ad: Ad? = null
    private var rewarded = false

    private lateinit var root: FrameLayout
    private lateinit var safe: FrameLayout
    private lateinit var frame: AspectFrame
    private lateinit var picture: ImageView
    private lateinit var backdrop: ImageView
    private lateinit var ring: CloseRing
    private lateinit var cta: CtaButton
    private lateinit var panel: LinearLayout
    private var pill: TextView? = null
    private var sound: SoundButton? = null
    private var texture: TextureView? = null
    private var player: MediaPlayer? = null
    private var playerReady = false
    private var muted = true

    private var resumed = false
    private var mediaShown = false
    private var visibility: Visibility? = null
    private var sheet: View? = null
    private var insetBottom = 0
    private var closed = false
    private var focusListener: AudioManager.OnAudioFocusChangeListener? = null

    // Rewarded: 0 playing, 1 asking the server, 2 earned, 3 not granted.
    private var state = 0
    private var playedMs = 0L
    private var needMs = 5000L
    private var lastTick = 0L
    private val tick = object : Runnable {
        override fun run() {
            tickNow()
            Net.main.postDelayed(this, 200L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = FullScreen.find(intent.getIntExtra(FullScreen.EXTRA, 0))
        if (s == null || s.started) {
            // Nothing to show (the app was restarted behind the ad): leave quietly.
            finish()
            return
        }
        session = s
        ad = s.ad
        rewarded = s.rewarded
        needMs = (if (s.ad.rewardSeconds > 0) s.ad.rewardSeconds else 5) * 1000L
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            val attrs = window.attributes
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
        build(s.ad)
        immersive()
        takeAudioFocus()
        s.begin()
        loadMedia(s.ad)
    }

    // ── Layout ──

    private fun build(a: Ad) {
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        backdrop = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.5f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(backdrop, FrameLayout.LayoutParams(-1, -1))

        safe = FrameLayout(this)
        root.addView(safe, FrameLayout.LayoutParams(-1, -1))

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        safe.addView(column, FrameLayout.LayoutParams(-1, -1))

        val holder = FrameLayout(this)
        column.addView(holder, LinearLayout.LayoutParams(-1, 0, 1f))
        frame = AspectFrame(this).apply { aspect = initialAspect(a) }
        holder.addView(frame, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        picture = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = a.headline
        }
        frame.addView(picture, FrameLayout.LayoutParams(-1, -1))
        frame.setOnClickListener { openAd() }

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(16))
            background = Ui.topRounded(0xE6101A29.toInt(), dpf(20f))
        }
        column.addView(panel, LinearLayout.LayoutParams(-1, -2))
        if (a.advertiserName.isNotEmpty()) {
            panel.addView(label(a.advertiserName, 12f, 0xFF94A3B8.toInt(), false))
        }
        if (a.headline.isNotEmpty()) {
            panel.addView(label(a.headline, 19f, Color.WHITE, true).apply { maxLines = 2 })
        }
        if (a.body.isNotEmpty()) {
            panel.addView(label(a.body, 14f, 0xFFCBD5E1.toInt(), false).apply { maxLines = 2 })
        }
        cta = CtaButton(this, a.cta.ifEmpty { getString(R.string.quearn_ads_learn_more) }, dpf(14f))
        cta.setOnClickListener { openAd() }
        panel.addView(cta, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(12) })

        // Top bar: the Ad chip, the reward pill, the sound switch and the close ring.
        val bar = FrameLayout(this)
        safe.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        val chips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        chips.addView(AdChip(this, true, a.about, true))
        if (a.test) {
            chips.addView(label(getString(R.string.quearn_ads_test), 11f, Color.WHITE, false).apply {
                background = Ui.round(0x8CF5B83D.toInt(), dpf(8f))
                setPadding(dp(8), dp(2), dp(8), dp(2))
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
        }
        bar.addView(chips, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.TOP).apply { setMargins(dp(12), dp(12), dp(12), 0) })

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (rewarded) {
            pill = label(getString(R.string.quearn_ads_reward_in, (needMs / 1000L).toInt()), 13f, Color.WHITE, true).apply {
                background = Ui.round(0x99000000.toInt(), dpf(16f))
                setPadding(dp(12), dp(6), dp(12), dp(6))
            }
            right.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        if (a.isVideo) {
            val button = SoundButton(this)
            button.muted = true
            button.setOnClickListener {
                muted = !muted
                button.muted = muted
                applyVolume()
            }
            sound = button
            right.addView(sound, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(8) })
        }
        ring = CloseRing(this)
        ring.quiet = Sdk.reduceMotion
        ring.setOnClickListener { requestClose() }
        right.addView(ring, LinearLayout.LayoutParams(dp(40), dp(40)))
        bar.addView(right, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.TOP).apply { setMargins(dp(12), dp(12), dp(12), 0) })

        val closeAfter = if (rewarded) 3000L else 5000L
        val video = if (a.isVideo && a.durationMs in 1L until closeAfter) maxOf(1500L, a.durationMs) else closeAfter
        ring.start(video)

        setContentView(root)
        safe.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            val l = insets.systemWindowInsetLeft
            @Suppress("DEPRECATION")
            val t = insets.systemWindowInsetTop
            @Suppress("DEPRECATION")
            val r = insets.systemWindowInsetRight
            @Suppress("DEPRECATION")
            val b = insets.systemWindowInsetBottom
            insetBottom = b
            v.setPadding(l, t, r, 0)
            panel.setPadding(dp(20), dp(14), dp(20), dp(16) + b)
            insets
        }
        safe.requestApplyInsets()
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        typeface = if (bold) Ui.BOLD else Ui.MEDIUM
        includeFontPadding = false
        setPadding(0, 0, 0, dp(4))
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    private fun initialAspect(a: Ad): Float = when {
        a.mediaW > 0 && a.mediaH > 0 -> a.mediaW.toFloat() / a.mediaH.toFloat()
        a.sizeW > 0 && a.sizeH > 0 -> a.sizeW.toFloat() / a.sizeH.toFloat()
        else -> 0f
    }

    @Suppress("DEPRECATION")
    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    // ── Media ──

    private fun loadMedia(a: Ad) {
        val dm = resources.displayMetrics
        val url = a.imageUrl
        if (url != null) {
            Images.loadWithBackdrop(url, dm.widthPixels, dm.heightPixels) { drawable, tiny ->
                if (closed) return@loadWithBackdrop
                showPicture(a, drawable, tiny)
            }
        } else if (a.isVideo) {
            startVideo(a)
        } else {
            mediaFailed()
        }
    }

    private fun showPicture(a: Ad, drawable: Drawable?, tiny: Bitmap?) {
        if (drawable != null) {
            picture.setImageDrawable(drawable)
            (drawable as? Animatable)?.start()
            if (frame.aspect <= 0f && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                frame.aspect = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.toFloat()
            }
            if (tiny != null) backdrop.setImageBitmap(tiny)
        }
        if (a.isVideo) {
            startVideo(a)
        } else if (drawable != null) {
            mediaDrawn()
        } else {
            mediaFailed()
        }
    }

    private fun startVideo(a: Ad) {
        val url = a.mediaUrl ?: return mediaFailed()
        val tv = TextureView(this)
        texture = tv
        frame.addView(tv, 0, FrameLayout.LayoutParams(-1, -1))
        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                prepare(url, Surface(st))
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    private fun prepare(url: String, surface: Surface) {
        try {
            val mp = MediaPlayer()
            player = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
            )
            mp.setDataSource(url)
            mp.setSurface(surface)
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setOnVideoSizeChangedListener { _, w, h ->
                if (w > 0 && h > 0) frame.aspect = w.toFloat() / h.toFloat()
            }
            mp.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    picture.visibility = View.GONE
                    mediaDrawn()
                }
                false
            }
            mp.setOnErrorListener { _, _, _ ->
                Sdk.report(QuearnAdError.MEDIA_ERROR)
                releasePlayer()
                texture?.let { frame.removeView(it) }
                texture = null
                sound?.visibility = View.GONE
                if (picture.drawable != null) mediaDrawn() else mediaFailed()
                true
            }
            mp.setOnPreparedListener {
                playerReady = true
                applyVolume()
                if (resumed && sheet == null) it.start()
            }
            mp.prepareAsync()
        } catch (t: Throwable) {
            Sdk.report(QuearnAdError.MEDIA_ERROR)
            releasePlayer()
            if (picture.drawable != null) mediaDrawn() else mediaFailed()
        }
    }

    private fun applyVolume() {
        val v = if (muted) 0f else 1f
        try {
            player?.setVolume(v, v)
        } catch (t: Throwable) {
            // The player is gone.
        }
    }

    private fun releasePlayer() {
        val mp = player ?: return
        player = null
        playerReady = false
        try {
            mp.setOnErrorListener(null)
            mp.release()
        } catch (t: Throwable) {
            // Already released.
        }
    }

    private fun pauseMedia() {
        try {
            if (playerReady) player?.pause()
            (picture.drawable as? Animatable)?.stop()
        } catch (t: Throwable) {
            // The player is gone.
        }
    }

    private fun resumeMedia() {
        try {
            if (playerReady) player?.start()
            (picture.drawable as? Animatable)?.start()
        } catch (t: Throwable) {
            // The player is gone.
        }
    }

    private fun mediaFailed() {
        val s = session ?: return
        Sdk.report(QuearnAdError.MEDIA_ERROR)
        s.failed(QuearnAdError.MEDIA_ERROR)
        close()
    }

    /** The picture (or the first video frame) is on screen: count it and start the reward clock. */
    private fun mediaDrawn() {
        val a = ad ?: return
        if (mediaShown) return
        mediaShown = true
        lastTick = SystemClock.uptimeMillis()
        Loader.markShown(a.id)
        visibility = Visibility(
            frame, a.viewArea, a.viewMs,
            onImpression = { Events.impression(a) },
            onViewable = { ms -> Events.viewable(a, ms) },
        ).also { it.start() }
        if (!Sdk.reduceMotion) cta.postDelayed({ cta.sheen(2) }, 700L)
    }

    // ── Time, reward ──

    private fun tickNow() {
        val now = SystemClock.uptimeMillis()
        if (resumed && mediaShown && sheet == null) {
            playedMs += now - lastTick
            if (rewarded && state == 0) {
                val left = ceil(maxOf(0L, needMs - playedMs) / 1000.0).toInt()
                pill?.text = getString(R.string.quearn_ads_reward_in, left)
                if (playedMs >= needMs) claim()
            }
        }
        lastTick = now
    }

    private fun claim() {
        val a = ad ?: return
        state = 1
        Events.reward(a, playedMs) { ok ->
            if (closed) return@reward
            if (ok) {
                state = 2
                session?.earned()
                val r = session?.reward
                pill?.text = if (r != null) "+${r.amount} ${r.label}" else getString(R.string.quearn_ads_reward_earned)
                pill?.background = Ui.goldButton(dpf(16f))
                pill?.setTextColor(Ui.GOLD_INK)
                celebrate()
                showContinue()
            } else {
                state = 3
                pill?.text = getString(R.string.quearn_ads_reward_unavailable)
            }
            ring.skip()
        }
    }

    private fun celebrate() {
        if (Sdk.reduceMotion) return
        val p = pill ?: return
        val loc = IntArray(2)
        p.getLocationInWindow(loc)
        val rl = IntArray(2)
        root.getLocationInWindow(rl)
        root.addView(Burst(this, (loc[0] - rl[0] + p.width / 2).toFloat(), (loc[1] - rl[1] + p.height / 2).toFloat()), FrameLayout.LayoutParams(-1, -1))
    }

    private fun showContinue() {
        val go = CtaButton(this, getString(R.string.quearn_ads_continue), dpf(14f))
        go.background = Ui.goldButton(dpf(14f))
        go.setTextColor(Ui.GOLD_INK)
        go.setOnClickListener { close() }
        panel.addView(go, 0, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
    }

    // ── Clicks, closing ──

    private fun openAd() {
        val a = ad ?: return
        cta.showBusy(true)
        session?.clicked()
        Clicks.open(this, a) { cta.showBusy(false) }
    }

    private fun requestClose() {
        if (closed || sheet != null) return
        if (rewarded && (state == 0 || state == 1)) {
            if (state == 0) showLeave()
            return
        }
        if (ring.isReady) close()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        requestClose()
    }

    private fun showLeave() {
        val left = maxOf(1, ceil(maxOf(0L, needMs - playedMs) / 1000.0).toInt())
        pauseMedia()
        ring.pause()
        val dim = FrameLayout(this)
        dim.setBackgroundColor(0xB3000000.toInt())
        dim.isClickable = true
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(20) + insetBottom)
            background = Ui.topRounded(Ui.SURFACE_DARK, dpf(24f))
        }
        box.addView(label(getString(R.string.quearn_ads_leave_title), 20f, Color.WHITE, true))
        box.addView(label(getString(R.string.quearn_ads_leave_body, left), 15f, 0xFFCBD5E1.toInt(), false).apply { setPadding(0, 0, 0, dp(16)) })
        val keep = CtaButton(this, getString(R.string.quearn_ads_keep), dpf(14f))
        keep.setOnClickListener { hideLeave() }
        box.addView(keep, LinearLayout.LayoutParams(-1, dp(52)))
        val leave = label(getString(R.string.quearn_ads_leave), 15f, 0xFF94A3B8.toInt(), true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setPadding(0, dp(14), 0, dp(6))
            setOnClickListener { close() }
        }
        box.addView(leave, LinearLayout.LayoutParams(-1, -2))
        dim.addView(box, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        root.addView(dim, ViewGroup.LayoutParams(-1, -1))
        sheet = dim
    }

    private fun hideLeave() {
        sheet?.let { root.removeView(it) }
        sheet = null
        lastTick = SystemClock.uptimeMillis()
        resumeMedia()
        ring.resume()
    }

    private fun close() {
        if (closed) return
        closed = true
        teardown()
        session?.ended()
        finish()
    }

    private fun teardown() {
        Net.main.removeCallbacks(tick)
        visibility?.stop()
        ring.release()
        releasePlayer()
        giveBackAudioFocus()
    }

    // ── Lifecycle ──

    override fun onResume() {
        super.onResume()
        if (session == null) return
        resumed = true
        lastTick = SystemClock.uptimeMillis()
        Net.main.removeCallbacks(tick)
        Net.main.postDelayed(tick, 200L)
        if (sheet == null) {
            resumeMedia()
            ring.resume()
        }
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        Net.main.removeCallbacks(tick)
        if (session != null) {
            pauseMedia()
            ring.pause()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (session != null) {
            closed = true
            teardown()
            session?.ended()
        }
    }

    // ── Sound: the ad takes the audio for itself, and hands it back ──

    @Suppress("DEPRECATION")
    private fun takeAudioFocus() {
        try {
            val am = getSystemService(AUDIO_SERVICE) as AudioManager
            val l = AudioManager.OnAudioFocusChangeListener { }
            focusListener = l
            am.requestAudioFocus(l, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        } catch (t: Throwable) {
            // Sound is a courtesy, not a requirement.
        }
    }

    @Suppress("DEPRECATION")
    private fun giveBackAudioFocus() {
        val l = focusListener ?: return
        focusListener = null
        try {
            (getSystemService(AUDIO_SERVICE) as AudioManager).abandonAudioFocus(l)
        } catch (t: Throwable) {
            // Nothing to give back.
        }
    }
}
