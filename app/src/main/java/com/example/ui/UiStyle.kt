package com.example.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R

object UiStyle {

    private var cachedTypeface: Typeface? = null

    fun font(context: Context): Typeface {
        val existing = cachedTypeface
        if (existing != null) return existing
        val loaded = try {
            Typeface.createFromAsset(context.applicationContext.assets, "fonts/open_sans.ttf")
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }
        cachedTypeface = loaded
        return loaded
    }

    @Suppress("DEPRECATION")
    fun color(context: Context, resId: Int): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            context.getColor(resId)
        } else {
            context.resources.getColor(resId)
        }
    }

    fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    fun dpF(context: Context, value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        )
    }

    fun homeBackground(context: Context): Drawable {
        val center = color(context, R.color.bg_center)
        val edge = color(context, R.color.bg_edge)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            gradientType = GradientDrawable.RADIAL_GRADIENT
            setGradientCenter(0.38f, 0.50f)
            gradientRadius = dpF(context, 460f)
            colors = intArrayOf(center, edge)
        }
    }

    fun roundedSurface(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokeWidthPx > 0) {
                setStroke(strokeWidthPx, strokeColor)
            }
        }
    }

    fun subtlePressSelector(context: Context, cornerRadiusDp: Int = 6): StateListDrawable {
        val pressedColor = color(context, R.color.pressed_highlight)
        val radius = dpF(context, cornerRadiusDp.toFloat())
        val pressed = roundedSurface(pressedColor, radius)
        val idle = ColorDrawable(Color.TRANSPARENT)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(android.R.attr.state_focused), pressed)
            addState(intArrayOf(), idle)
        }
    }

    fun makeActionText(
        context: Context,
        text: String,
        colorRes: Int = R.color.text_primary,
        textSizeSp: Float = 18f,
        leftPaddingDp: Int = 20,
        rightPaddingDp: Int = 20,
        verticalPaddingDp: Int = 12
    ): TextView {
        return TextView(context).apply {
            this.text = text
            typeface = font(context)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            setTextColor(color(context, colorRes))
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(context, 48)
            setPadding(
                dp(context, leftPaddingDp),
                dp(context, verticalPaddingDp),
                dp(context, rightPaddingDp),
                dp(context, verticalPaddingDp)
            )
            background = subtlePressSelector(context, cornerRadiusDp = 4)
            isClickable = true
            isFocusable = true
        }
    }

    fun makeDivider(context: Context, marginHorizontalDp: Int = 0): View {
        return View(context).apply {
            setBackgroundColor(color(context, R.color.divider_subtle))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                maxOf(1, dp(context, 1) / 2)
            ).apply {
                val mh = dp(context, marginHorizontalDp)
                setMargins(mh, 0, mh, 0)
            }
        }
    }

    fun applySystemBars(activity: Activity, fullscreen: Boolean) {
        val window = activity.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            if (fullscreen) {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    )
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
    }

    fun applySafePadding(
        target: View,
        extraLeftDp: Int = 0,
        extraTopDp: Int = 0,
        extraRightDp: Int = 0,
        extraBottomDp: Int = 0,
        includeStatusBarWhenHidden: Boolean = false
    ) {
        val ctx = target.context
        val exL = dp(ctx, extraLeftDp)
        val exT = dp(ctx, extraTopDp)
        val exR = dp(ctx, extraRightDp)
        val exB = dp(ctx, extraBottomDp)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            target.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
                val topInset = if (includeStatusBarWhenHidden) maxOf(bars.top, cutout.top) else cutout.top
                val bottomInset = if (includeStatusBarWhenHidden) bars.bottom else maxOf(bars.bottom, cutout.bottom)
                v.setPadding(
                    maxOf(bars.left, cutout.left) + exL,
                    topInset + exT,
                    maxOf(bars.right, cutout.right) + exR,
                    bottomInset + exB
                )
                insets
            }
            target.requestApplyInsets()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            @Suppress("DEPRECATION")
            target.setOnApplyWindowInsetsListener { v, insets ->
                val topInset = if (includeStatusBarWhenHidden) insets.systemWindowInsetTop else 0
                val bottomInset = insets.systemWindowInsetBottom
                v.setPadding(
                    insets.systemWindowInsetLeft + exL,
                    topInset + exT,
                    insets.systemWindowInsetRight + exR,
                    bottomInset + exB
                )
                insets
            }
            target.requestApplyInsets()
        } else {
            val topFallback = if (includeStatusBarWhenHidden) getDimenPx(ctx, "status_bar_height") else 0
            val bottomFallback = getDimenPx(ctx, "navigation_bar_height")
            target.setPadding(exL, topFallback + exT, exR, bottomFallback + exB)
        }
    }

    private fun getDimenPx(context: Context, name: String): Int {
        val resId = context.resources.getIdentifier(name, "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else 0
    }

    fun createDarkDialog(context: Context, contentView: View): Dialog {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedSurface(
                fillColor = color(context, R.color.surface_panel),
                radiusPx = dpF(context, 10f),
                strokeColor = color(context, R.color.divider_subtle),
                strokeWidthPx = maxOf(1, dp(context, 1))
            )
            addView(
                contentView,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        dialog.setContentView(panel)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val widthPx = minOf(
                (context.resources.displayMetrics.widthPixels * 0.88f).toInt(),
                dp(context, 420)
            )
            setLayout(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.68f)
        }
        return dialog
    }
}
