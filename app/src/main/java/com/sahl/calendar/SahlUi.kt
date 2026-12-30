package com.sahl.calendar

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.aly.typography.ArabicFonts
import java.util.Locale

/**
 * Canonical classic SahlOS UI kit for SahlCalendar: pure platform Views only.
 * Zero AlertDialog.Builder, zero stock Switch/SeekBar, zero AndroidX/Material.
 * Dark Emerald (#0F1715 / #18221F / #1E2925 / #1E8A70) with restrained Sahl Gold (#E2C25B) micro-accents.
 */
object SahlUi {
    const val BG_DARK = 0xFF0F1715.toInt()
    const val SURFACE_DARK = 0xFF18221F.toInt()
    const val SURFACE_ALT_DARK = 0xFF1E2925.toInt()
    const val RING_DARK = 0xFF2A3531.toInt()
    const val EMERALD_DARK = 0xFF0A2A23.toInt()
    const val EMERALD = 0xFF0B5D4B.toInt()
    const val EMERALD_LIGHT = 0xFF1E8A70.toInt()
    const val GOLD = 0xFFE2C25B.toInt()
    const val GOLD_LIGHT = 0xFFD4AF37.toInt()

    class Palette(val dark: Boolean) {
        val bg = if (dark) BG_DARK else 0xFFF7F5EE.toInt()
        val surface = if (dark) SURFACE_DARK else 0xFFFFFFFF.toInt()
        val surfaceAlt = if (dark) SURFACE_ALT_DARK else 0xFFF9F7F2.toInt()
        val ink = if (dark) 0xFFEDEBE4.toInt() else 0xFF1B2A26.toInt()
        val muted = if (dark) 0xFF9BA8A3.toInt() else 0xFF5E6B66.toInt()
        val ring = if (dark) RING_DARK else 0xFFDDD8CC.toInt()
        val gold = if (dark) GOLD else GOLD_LIGHT
        val goldSoft = if (dark) 0x24E2C25B else 0x1FD4AF37
        val green = if (dark) EMERALD_LIGHT else EMERALD
        val emeraldDark = if (dark) EMERALD_DARK else 0xFF073D32.toInt()
        val greenSoft = if (dark) 0xFF16342A.toInt() else 0xFFE2F2EA.toInt()
        val switchOff = if (dark) 0xFF2B3A35.toInt() else 0xFFD5DCD9.toInt()
        val danger = if (dark) 0xFFEF7B7B.toInt() else 0xFFB23A3A.toInt()
        val dangerSoft = if (dark) 0xFF3A1D1D.toInt() else 0xFFF8E3E3.toInt()
    }

    class Action(
        val label: String,
        val primary: Boolean = false,
        val danger: Boolean = false,
        val dismiss: Boolean = true,
        val onClick: () -> Unit = {},
    )

    fun localize(base: Context): Context {
        val lang = Prefs(base).lang
        if (lang == "system") return base
        val cfg = Configuration(base.resources.configuration)
        val locale = Locale(lang)
        cfg.setLocale(locale)
        cfg.setLayoutDirection(locale)
        return base.createConfigurationContext(cfg)
    }

    fun isArabic(ctx: Context): Boolean = ctx.resources.configuration.locales[0].language == "ar"

    fun isDark(ctx: Context): Boolean = when (Prefs(ctx).theme) {
        "dark" -> true
        "light" -> false
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun palette(ctx: Context) = Palette(isDark(ctx))

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun applyFont(root: View) { runCatching { ArabicFonts.watchRoot(root) } }

    fun applyFont(window: Window?) { runCatching { ArabicFonts.watch(window) } }

    fun edgeToEdge(a: Activity) {
        val w = a.window
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        @Suppress("DEPRECATION")
        run {
            w.statusBarColor = Color.TRANSPARENT
            w.navigationBarColor = Color.TRANSPARENT
        }
        if (Build.VERSION.SDK_INT >= 28) {
            w.attributes = w.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            w.isNavigationBarContrastEnforced = false
        }
    }

    fun applySystemBarAppearance(a: Activity, p: Palette) {
        val light = !p.dark
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            a.window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            @Suppress("DEPRECATION")
            run {
                var f = a.window.decorView.systemUiVisibility
                val bits = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                f = if (light) f or bits else f and bits.inv()
                a.window.decorView.systemUiVisibility = f
            }
        }
    }

    fun applyInsets(view: View) {
        val l = view.paddingLeft
        val t = view.paddingTop
        val r = view.paddingRight
        val b = view.paddingBottom
        view.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(
                    WindowInsets.Type.statusBars() or
                        WindowInsets.Type.displayCutout() or
                        WindowInsets.Type.navigationBars()
                )
                val ime = insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(l + bars.left, t + bars.top, r + bars.right, b + maxOf(bars.bottom, ime.bottom))
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    l + insets.systemWindowInsetLeft,
                    t + insets.systemWindowInsetTop,
                    r + insets.systemWindowInsetRight,
                    b + insets.systemWindowInsetBottom,
                )
            }
            insets
        }
        view.requestApplyInsets()
    }

    fun shape(fill: Int, radiusPx: Int, strokePx: Int = 0, stroke: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radiusPx.toFloat()
        if (strokePx > 0) setStroke(strokePx, stroke)
    }

    fun oval(fill: Int, strokePx: Int = 0, stroke: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        if (strokePx > 0) setStroke(strokePx, stroke)
    }

    fun ripple(content: Drawable?, color: Int, radiusPx: Int): Drawable {
        val mask = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = radiusPx.toFloat() }
        val rc = Color.argb(52, Color.red(color), Color.green(color), Color.blue(color))
        return RippleDrawable(ColorStateList.valueOf(rc), content, mask)
    }

    fun text(ctx: Context, value: String, sizeSp: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    fun iconButton(ctx: Context, iconRes: Int, contentDesc: String, tint: Int, sizeDp: Int = 40, onClick: () -> Unit): ImageView {
        val s = dp(ctx, sizeDp)
        val pad = dp(ctx, 9)
        return ImageView(ctx).apply {
            setImageResource(iconRes)
            setColorFilter(tint)
            contentDescription = contentDesc
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(pad, pad, pad, pad)
            background = ripple(null, tint, s / 2)
            isClickable = true
            isFocusable = true
            layoutParams = ViewGroup.LayoutParams(s, s)
            setOnClickListener { onClick() }
        }
    }

    fun pill(
        ctx: Context,
        label: String,
        bgColor: Int,
        fgColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        onClick: (() -> Unit)? = null,
    ): TextView = TextView(ctx).apply {
        text = label
        textSize = 12f
        setTextColor(fgColor)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        val h = dp(ctx, 12)
        val v = dp(ctx, 6)
        setPadding(h, v, h, v)
        val r = dp(ctx, 20)
        val base = shape(bgColor, r, if (strokeColor != Color.TRANSPARENT) dp(ctx, 1) else 0, strokeColor)
        background = if (onClick != null) ripple(base, fgColor, r) else base
        if (onClick != null) {
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    /** Custom animated Sahl toggle switch (zero stock Switch, RTL-aware, TalkBack-friendly). */
    class SahlSwitch(ctx: Context, private val p: Palette, initial: Boolean = false) : View(ctx) {
        var checked: Boolean = initial
            set(v) {
                if (field != v) {
                    field = v
                    animateThumb(if (v) 1f else 0f)
                }
            }
        var onToggle: ((Boolean) -> Unit)? = null

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var progress: Float = if (initial) 1f else 0f
        private var animator: android.animation.ValueAnimator? = null

        init {
            isClickable = true
            isFocusable = true
            setOnClickListener {
                checked = !checked
                onToggle?.invoke(checked)
            }
        }

        private fun animateThumb(target: Float) {
            animator?.cancel()
            animator = android.animation.ValueAnimator.ofFloat(progress, target).apply {
                duration = 170L
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "android.widget.Switch"
            info.isCheckable = true
            info.isChecked = checked
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(dp(context, 48), dp(context, 28))
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val r = h / 2f
            val inset = dp(context, 1).toFloat()
            rect.set(inset, inset, w - inset, h - inset)
            paint.style = Paint.Style.FILL
            paint.color = if (progress > 0.5f) p.green else p.switchOff
            canvas.drawRoundRect(rect, r, r, paint)
            if (progress > 0.1f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.3f * context.resources.displayMetrics.density
                paint.color = Color.argb((180 * progress).toInt().coerceIn(0, 255), Color.red(p.gold), Color.green(p.gold), Color.blue(p.gold))
                canvas.drawRoundRect(rect, r, r, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            val pad = 3.5f * context.resources.displayMetrics.density
            val knobR = r - pad
            val minCx = pad + knobR
            val maxCx = w - pad - knobR
            val visualProgress = if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - progress else progress
            val cx = minCx + (maxCx - minCx) * visualProgress
            canvas.drawCircle(cx, r, knobR, paint)
        }
    }

    /** Custom Sahl rounded dialog / sheet (zero AlertDialog.Builder). */
    fun showDialog(
        activity: Activity,
        p: Palette,
        title: String,
        body: View?,
        actions: List<Action>,
        cancelable: Boolean = true,
    ): Dialog {
        val d = Dialog(activity)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setCancelable(cancelable)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(activity, 20)
            setPadding(pad, pad, pad, pad)
            background = shape(p.surface, dp(activity, 22), dp(activity, 1), p.ring)
        }

        root.addView(text(activity, title, 18f, p.ink, true).apply {
            setPadding(0, 0, 0, dp(activity, 12))
        })

        if (body != null) {
            val scroll = ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                clipToPadding = false
                setPadding(0, 0, 0, dp(activity, 12))
                addView(body)
            }
            root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
                bottomMargin = dp(activity, 14)
            })
        }

        if (actions.isNotEmpty()) {
            val bar = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }
            actions.forEachIndexed { idx, act ->
                val bg = when {
                    act.danger -> p.dangerSoft
                    act.primary -> p.green
                    else -> p.surfaceAlt
                }
                val fg = when {
                    act.danger -> p.danger
                    act.primary -> Color.WHITE
                    else -> p.ink
                }
                val btn = pill(activity, act.label, bg, fg, if (act.primary || act.danger) Color.TRANSPARENT else p.ring) {
                    act.onClick()
                    if (act.dismiss) d.dismiss()
                }
                btn.textSize = 13f
                btn.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10))
                bar.addView(btn, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    if (idx > 0) marginStart = dp(activity, 8)
                })
            }
            root.addView(bar)
        }

        val frame = FrameLayout(activity).apply {
            val m = dp(activity, 18)
            setPadding(m, m, m, m)
            addView(root, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
        }
        applyInsets(frame)
        d.setContentView(frame)
        d.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        applyFont(d.window)
        d.show()
        return d
    }

    fun showMessage(activity: Activity, p: Palette, title: String, message: String, actions: List<Action>) {
        val tv = text(activity, message, 14f, p.muted)
        showDialog(activity, p, title, tv, actions)
    }
}
