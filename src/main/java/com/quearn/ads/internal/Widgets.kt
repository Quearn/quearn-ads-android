package com.quearn.ads.internal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.quearn.ads.R
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The "Ad" mark with the "Ads by Quearn" link (it opens the ad's `about` page). [full] spells out "Ads by Quearn"
 * where there is room; the spoken label always says it.
 */
internal class AdChip(context: Context, full: Boolean, private val about: String, large: Boolean = false) : TextView(context) {
    init {
        val ad = context.getString(R.string.quearn_ads_ad)
        text = if (full) ad + " · " + context.getString(R.string.quearn_ads_by) + " ⓘ" else "$ad ⓘ"
        textSize = if (large) 12f else 10f
        setTextColor(Color.WHITE)
        typeface = Ui.MEDIUM
        includeFontPadding = false
        setSingleLine(true)
        val h = context.dp(if (large) 10 else 6)
        val v = context.dp(if (large) 6 else 3)
        setPadding(h, v, h, v)
        background = Ui.round(0x8C000000.toInt(), context.dpf(if (large) 14f else 9f))
        contentDescription = context.getString(R.string.quearn_ads_about)
        isClickable = true
        isFocusable = true
        setOnClickListener { Clicks.page(context, about) }
    }
}

/**
 * The close control: a ring that counts down, then pops into an ×. Its clock runs only while [resume]d, so time
 * spent away from the screen does not count. Timing uses the system clock, never animator durations (which phones
 * can switch off).
 */
internal class CloseRing(context: Context) : View(context) {
    var onReady: (() -> Unit)? = null
    /** Counts without drawing: the × simply appears when the time is up. */
    var quiet = false
    var isReady = false
        private set

    private val timer = Handler(Looper.getMainLooper())
    private var totalMs = 0L
    private var usedMs = 0L
    private var runningSince = 0L
    private var popAt = 0L
    private val readyTask = Runnable { becomeReady() }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x73000000 }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x40FFFFFF
        strokeWidth = context.dpf(2.5f)
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = context.dpf(2.5f)
        strokeCap = Paint.Cap.ROUND
    }
    private val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Ui.MEDIUM
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, context.resources.displayMetrics)
    }
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = context.dpf(2.2f)
        strokeCap = Paint.Cap.ROUND
    }
    private val oval = RectF()

    init {
        isClickable = true
        isFocusable = true
        isEnabled = false
    }

    fun start(ms: Long) {
        totalMs = ms
        usedMs = 0L
        runningSince = 0L
        if (ms <= 0L) becomeReady() else resume()
    }

    fun pause() {
        if (runningSince == 0L) return
        usedMs += SystemClock.uptimeMillis() - runningSince
        runningSince = 0L
        timer.removeCallbacks(readyTask)
    }

    fun resume() {
        if (isReady || totalMs <= 0L || runningSince != 0L) return
        runningSince = SystemClock.uptimeMillis()
        timer.removeCallbacks(readyTask)
        timer.postDelayed(readyTask, maxOf(0L, totalMs - usedMs))
        updateLabel()
        invalidate()
    }

    fun skip() {
        timer.removeCallbacks(readyTask)
        becomeReady()
    }

    fun release() {
        timer.removeCallbacks(readyTask)
    }

    private fun elapsed(): Long = usedMs + if (runningSince != 0L) SystemClock.uptimeMillis() - runningSince else 0L

    private fun secondsLeft(): Int = ceil(maxOf(0L, totalMs - elapsed()) / 1000.0).toInt()

    private fun updateLabel() {
        contentDescription = context.getString(R.string.quearn_ads_close_in, secondsLeft())
    }

    private fun becomeReady() {
        if (isReady) return
        isReady = true
        runningSince = 0L
        isEnabled = true
        contentDescription = context.getString(R.string.quearn_ads_close)
        popAt = SystemClock.uptimeMillis()
        invalidate()
        onReady?.invoke()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val r = min(w, h) / 2f
        val cx = w / 2f
        val cy = h / 2f
        if (!isReady) {
            if (quiet) return
            canvas.drawCircle(cx, cy, r, fill)
            val inset = arc.strokeWidth / 2f + context.dpf(3f)
            oval.set(cx - r + inset, cy - r + inset, cx + r - inset, cy + r - inset)
            canvas.drawOval(oval, track)
            val left = 1f - (elapsed().toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            canvas.drawArc(oval, -90f, 360f * left, false, arc)
            val ty = cy - (digits.descent() + digits.ascent()) / 2f
            canvas.drawText(secondsLeft().toString(), cx, ty, digits)
            if (runningSince != 0L) postInvalidateOnAnimation()
            return
        }
        val t = if (Sdk.reduceMotion) 1f else ((SystemClock.uptimeMillis() - popAt) / 320f).coerceIn(0f, 1f)
        val s = backOut(t)
        canvas.save()
        canvas.scale(s, s, cx, cy)
        canvas.drawCircle(cx, cy, r, fill)
        val a = r * 0.34f
        canvas.drawLine(cx - a, cy - a, cx + a, cy + a, cross)
        canvas.drawLine(cx - a, cy + a, cx + a, cy - a, cross)
        canvas.restore()
        if (t < 1f) postInvalidateOnAnimation()
    }

    private fun backOut(t: Float): Float {
        val k = 2.2f
        val x = t - 1f
        return x * x * ((k + 1f) * x + k) + 1f
    }
}

/** A short burst of confetti from one point, drawn frame by frame for 1.3 seconds; then it removes itself. */
internal class Burst(context: Context, originX: Float, originY: Float) : View(context) {
    private class Bit(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var rot: Float,
        val spin: Float,
        val size: Float,
        val color: Int,
        val round: Boolean,
    )

    private val bits = ArrayList<Bit>(60)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = context.resources.displayMetrics.density
    private var start = 0L
    private var last = 0L

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val colors = intArrayOf(Ui.GOLD, Ui.GOLD_LIGHT, Ui.SKY, Ui.TEAL, Ui.LIME, Color.WHITE)
        val rnd = java.util.Random()
        for (i in 0 until 60) {
            val angle = rnd.nextDouble() * Math.PI * 2.0
            val speed = (220f + rnd.nextFloat() * 560f) * density
            bits.add(
                Bit(
                    x = originX,
                    y = originY,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat() - 240f * density,
                    rot = rnd.nextFloat() * 360f,
                    spin = (rnd.nextFloat() - 0.5f) * 900f,
                    size = (3f + rnd.nextFloat() * 4f) * density,
                    color = colors[rnd.nextInt(colors.size)],
                    round = rnd.nextBoolean(),
                )
            )
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start = SystemClock.uptimeMillis()
        last = start
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val t = (now - start) / 1300f
        if (t >= 1f) {
            post { (parent as? ViewGroup)?.removeView(this) }
            return
        }
        val dt = (now - last).coerceIn(0L, 48L) / 1000f
        last = now
        val fade = if (t < 0.6f) 1f else 1f - (t - 0.6f) / 0.4f
        val gravity = 1500f * density
        for (b in bits) {
            b.vy += gravity * dt
            b.vx *= 0.985f
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.rot += b.spin * dt
            paint.color = b.color
            paint.alpha = (255f * fade).roundToInt().coerceIn(0, 255)
            canvas.save()
            canvas.rotate(b.rot, b.x, b.y)
            if (b.round) {
                canvas.drawCircle(b.x, b.y, b.size * 0.55f, paint)
            } else {
                canvas.drawRect(b.x - b.size, b.y - b.size * 0.4f, b.x + b.size, b.y + b.size * 0.4f, paint)
            }
            canvas.restore()
        }
        postInvalidateOnAnimation()
    }
}

/** The placeholder while a banner loads: a soft light sweeping across (still when motion is reduced). */
internal class Shimmer(context: Context, dark: Boolean, private val radius: Float) : View(context) {
    private val shineColor = if (dark) 0x26FFFFFF else 0xB3FFFFFF.toInt()
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0xFF162235.toInt() else 0xFFEEF2F6.toInt() }
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val shift = Matrix()
    private var shader: LinearGradient? = null
    private val t0 = SystemClock.uptimeMillis()

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        shader = LinearGradient(0f, 0f, maxOf(1f, w * 0.6f), 0f, intArrayOf(0, shineColor, 0), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        box.set(0f, 0f, w, h)
        canvas.drawRoundRect(box, radius, radius, basePaint)
        val s = shader ?: return
        if (Sdk.reduceMotion) return
        val t = ((SystemClock.uptimeMillis() - t0) % 1500L) / 1500f
        shift.setTranslate(-w * 0.6f + t * w * 1.6f, 0f)
        s.setLocalMatrix(shift)
        shinePaint.shader = s
        canvas.drawRoundRect(box, radius, radius, shinePaint)
        if (isAttachedToWindow) postInvalidateOnAnimation()
    }
}

/** The call to action: brand gradient, a press that gives a little, and a light sheen that crosses it. */
internal class CtaButton(context: Context, label: String, private val radius: Float) : TextView(context) {
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val box = RectF()
    private val shift = Matrix()
    private var sheenShader: LinearGradient? = null
    private var sheenStart = 0L
    private var sheenLeft = 0

    init {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        typeface = Ui.BOLD
        textSize = 16f
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        background = Ui.brandButton(radius)
        isClickable = true
        isFocusable = true
        val p = context.dp(16)
        setPadding(p, 0, p, 0)
    }

    /** Sweeps the sheen [times] times, with a pause between. */
    fun sheen(times: Int) {
        if (Sdk.reduceMotion || times <= 0) return
        sheenLeft = times
        sheenStart = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    /** Dims the button while a click is on its way. */
    fun showBusy(on: Boolean) {
        alpha = if (on) 0.72f else 1f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        clip.reset()
        box.set(0f, 0f, w.toFloat(), h.toFloat())
        clip.addRoundRect(box, radius, radius, Path.Direction.CW)
        sheenShader = LinearGradient(0f, 0f, maxOf(1f, h * 1.6f), 0f, intArrayOf(0, 0x59FFFFFF, 0), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val s = if (isPressed) 0.97f else 1f
        if (scaleX != s) animate().scaleX(s).scaleY(s).setDuration(120L).start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val shader = sheenShader ?: return
        if (sheenLeft <= 0) return
        val now = SystemClock.uptimeMillis()
        val run = 900L
        val rest = 700L
        val passed = now - sheenStart
        if (passed >= run) {
            if (passed >= run + rest) {
                sheenLeft--
                sheenStart = now
            }
            if (sheenLeft > 0) postInvalidateOnAnimation()
            return
        }
        val t = passed.toFloat() / run.toFloat()
        val w = width.toFloat()
        val band = height * 1.6f
        shift.setTranslate(-band + t * (w + band), 0f)
        shader.setLocalMatrix(shift)
        sheenPaint.shader = shader
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(0f, 0f, w, height.toFloat(), sheenPaint)
        canvas.restore()
        postInvalidateOnAnimation()
    }
}

/** Sound on and off for video ads: a speaker with waves, or crossed out. */
internal class SoundButton(context: Context) : View(context) {
    var muted: Boolean = true
        set(value) {
            field = value
            contentDescription = context.getString(R.string.quearn_ads_sound) + if (value) " off" else " on"
            invalidate()
        }

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x73000000 }
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1.8f)
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val oval = RectF()

    init {
        isClickable = true
        isFocusable = true
        muted = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val r = min(w, h) / 2f
        canvas.drawCircle(w / 2f, h / 2f, r, bg)
        val u = r / 10f
        val cx = w / 2f - 2f * u
        val cy = h / 2f
        path.reset()
        path.moveTo(cx - 4f * u, cy - 2f * u)
        path.lineTo(cx - 1f * u, cy - 2f * u)
        path.lineTo(cx + 2f * u, cy - 5f * u)
        path.lineTo(cx + 2f * u, cy + 5f * u)
        path.lineTo(cx - 1f * u, cy + 2f * u)
        path.lineTo(cx - 4f * u, cy + 2f * u)
        path.close()
        canvas.drawPath(path, fg)
        if (muted) {
            val x0 = cx + 4f * u
            canvas.drawLine(x0, cy - 2.2f * u, x0 + 4.4f * u, cy + 2.2f * u, line)
            canvas.drawLine(x0, cy + 2.2f * u, x0 + 4.4f * u, cy - 2.2f * u, line)
        } else {
            oval.set(cx - 1f * u, cy - 3.5f * u, cx + 6f * u, cy + 3.5f * u)
            canvas.drawArc(oval, -50f, 100f, false, line)
            oval.set(cx - 2f * u, cy - 6.5f * u, cx + 9f * u, cy + 6.5f * u)
            canvas.drawArc(oval, -50f, 100f, false, line)
        }
    }
}

/** A frame that takes the shape of its picture or video ([aspect] = width / height) inside the space it is given. */
internal class AspectFrame(context: Context) : FrameLayout(context) {
    var aspect: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = View.MeasureSpec.getSize(widthMeasureSpec)
        val h = View.MeasureSpec.getSize(heightMeasureSpec)
        if (aspect <= 0f || w <= 0 || h <= 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        var fw = w
        var fh = (w / aspect).roundToInt()
        if (fh > h) {
            fh = h
            fw = (h * aspect).roundToInt()
        }
        super.onMeasure(
            View.MeasureSpec.makeMeasureSpec(fw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(fh, View.MeasureSpec.EXACTLY)
        )
    }
}

/** The "Ad ⓘ" mark drawn over a native ad view the app laid out itself (in its view overlay). */
internal class ChipDrawable(context: Context, private val label: String) : Drawable() {
    private val density = context.resources.displayMetrics.density
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8C000000.toInt() }
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Ui.MEDIUM
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, context.resources.displayMetrics)
    }
    private val box = RectF()

    /** Puts the mark in the top end corner of a view of this size. */
    fun place(viewWidth: Int, rtl: Boolean) {
        val pad = 6f * density
        val h = 18f * density
        val m = 4f * density
        val w = fg.measureText(label) + pad * 2f
        val left = if (rtl) m else viewWidth - m - w
        setBounds(left.roundToInt(), m.roundToInt(), (left + w).roundToInt(), (m + h).roundToInt())
    }

    override fun draw(canvas: Canvas) {
        box.set(bounds)
        val r = box.height() / 2f
        canvas.drawRoundRect(box, r, r, bg)
        val y = box.centerY() - (fg.descent() + fg.ascent()) / 2f
        canvas.drawText(label, box.left + 6f * density, y, fg)
    }

    override fun setAlpha(alpha: Int) {
        bg.alpha = alpha * 0x8C / 255
        fg.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fg.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
