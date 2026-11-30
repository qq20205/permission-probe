package org.doubao.probe

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 一组极简的、用代码构建的 UI 工具，避免引入任何 androidx 依赖，
 * 让 CI 构建链保持最小依赖、最高成功率。
 */
object Ui {
    const val BG = "#0E1014"
    const val CARD = "#181B22"
    const val CARD2 = "#232833"
    const val ACCENT = "#5AA9FF"
    const val TEXT = "#E9ECF1"
    const val MUTED = "#8B93A1"
    const val OK = "#3DDC84"
    const val BAD = "#FF6B6B"
    const val WARN = "#FFC65C"

    fun dp(ctx: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()

    fun sp(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, ctx.resources.displayMetrics)

    fun rounded(color: String, radiusDp: Float, ctx: Context): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(Color.parseColor(color))
        d.cornerRadius = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, radiusDp, ctx.resources.displayMetrics
        )
        return d
    }

    fun card(ctx: Context, title: String, sub: String? = null): LinearLayout {
        val wrap = LinearLayout(ctx)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.background = rounded(CARD, 16f, ctx)
        wrap.setPadding(dp(ctx, 14f), dp(ctx, 13f), dp(ctx, 14f), dp(ctx, 14f))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(ctx, 10f)
        wrap.layoutParams = lp

        wrap.addView(label(ctx, title, 16f, TEXT, true))
        if (sub != null) {
            val s = muted(ctx, sub, 11.5f)
            s.setPadding(0, dp(ctx, 4f), 0, 0)
            wrap.addView(s)
        }
        return wrap
    }

    fun body(ctx: Context): LinearLayout {
        val b = LinearLayout(ctx)
        b.orientation = LinearLayout.VERTICAL
        b.setPadding(0, dp(ctx, 8f), 0, 0)
        return b
    }

    fun label(
        ctx: Context,
        text: String,
        sizeSp: Float = 13f,
        color: String = TEXT,
        bold: Boolean = false
    ): TextView {
        val t = TextView(ctx)
        t.text = text
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        t.setTextColor(Color.parseColor(color))
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD)
        t.setLineSpacing(dp(ctx, 2f).toFloat(), 1f)
        return t
    }

    fun muted(ctx: Context, text: String, sizeSp: Float = 12f): TextView {
        val t = label(ctx, text, sizeSp, MUTED, false)
        t.alpha = 0.95f
        return t
    }

    fun mono(ctx: Context, text: String, sizeSp: Float = 11.5f, color: String = ACCENT): TextView {
        val t = label(ctx, text, sizeSp, color, false)
        t.typeface = Typeface.MONOSPACE
        return t
    }

    fun button(ctx: Context, text: String, primary: Boolean = false): Button {
        val b = Button(ctx)
        b.text = text
        b.isAllCaps = false
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        b.setTextColor(Color.WHITE)
        b.background = rounded(if (primary) "#2A6FDB" else CARD2, 10f, ctx)
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.rightMargin = dp(ctx, 8f)
        lp.topMargin = dp(ctx, 10f)
        b.layoutParams = lp
        b.setPadding(dp(ctx, 14f), dp(ctx, 6f), dp(ctx, 14f), dp(ctx, 6f))
        b.minHeight = 0
        b.minimumHeight = 0
        return b
    }

    fun buttonRow(ctx: Context): LinearLayout {
        val r = LinearLayout(ctx)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.START
        return r
    }

    fun kv(ctx: Context, k: String, v: String): LinearLayout {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(ctx, 3f), 0, dp(ctx, 3f))

        val key = label(ctx, k, 12f, MUTED, false)
        val keyLp = LinearLayout.LayoutParams(dp(ctx, 108f), ViewGroup.LayoutParams.WRAP_CONTENT)
        key.layoutParams = keyLp

        val value = label(ctx, v, 12f, TEXT, false)
        value.layoutParams = LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        )

        row.addView(key)
        row.addView(value)
        return row
    }

    fun divider(ctx: Context): android.view.View {
        val v = android.view.View(ctx)
        v.setBackgroundColor(Color.parseColor("#2A2F3A"))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1f)
        )
        lp.topMargin = dp(ctx, 8f)
        lp.bottomMargin = dp(ctx, 4f)
        v.layoutParams = lp
        return v
    }

    fun tinyChip(ctx: Context, text: String, color: String): TextView {
        val t = label(ctx, text, 10.5f, color, true)
        t.background = rounded("#1E2430", 6f, ctx)
        t.setPadding(dp(ctx, 6f), dp(ctx, 2f), dp(ctx, 6f), dp(ctx, 2f))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.rightMargin = dp(ctx, 6f)
        t.layoutParams = lp
        return t
    }
}
