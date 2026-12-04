package com.example.stressguard

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import com.example.stressguard.ui.fitSystemBars
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/** Small native views shared by the invitation, sharing, and viewer screens. */
internal object SharingViews {
    fun dp(context: Context, value: Int): Int = (context.resources.displayMetrics.density * value).toInt()

    fun screen(activity: AppCompatActivity, title: String, back: Boolean = true): LinearLayout {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(activity, R.color.canvas))
        }
        val toolbar = MaterialToolbar(activity).apply {
            this.title = title
            if (back) {
                setNavigationIcon(R.drawable.ic_arrow_back)
                setNavigationOnClickListener { activity.onBackPressedDispatcher.onBackPressed() }
            }
        }
        root.addView(toolbar, LinearLayout.LayoutParams(-1, dp(activity, 56)))
        val scroll = ScrollView(activity).apply { isFillViewport = true }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 40))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        activity.setContentView(root)
        activity.fitSystemBars(top = root, bottom = scroll)
        return content
    }

    fun text(context: Context, value: String, size: Float = 15f, strong: Boolean = false): TextView =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(ContextCompat.getColor(context, if (strong) R.color.text_primary else R.color.text_secondary))
            if (strong) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(dp(context, 3).toFloat(), 1f)
        }

    fun heading(container: LinearLayout, value: String) {
        val view = text(container.context, value, 20f, strong = true)
        container.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(container.context, 22) })
    }

    fun paragraph(container: LinearLayout, value: String) {
        container.addView(text(container.context, value), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(container.context, 8)
        })
    }

    fun button(container: LinearLayout, label: String, onClick: () -> Unit): MaterialButton {
        val button = MaterialButton(container.context).apply {
            text = label
            minHeight = dp(context, 48)
            isAllCaps = false
            setOnClickListener { onClick() }
        }
        container.addView(button, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(container.context, 12)
        })
        return button
    }

    fun card(container: LinearLayout, title: String, detail: String): LinearLayout {
        val context = container.context
        val card = MaterialCardView(context).apply {
            radius = dp(context, 16).toFloat()
            strokeWidth = dp(context, 1)
            strokeColor = ContextCompat.getColor(context, R.color.outline)
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface))
        }
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 16))
        }
        inner.addView(text(context, title, 17f, strong = true))
        inner.addView(text(context, detail), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(context, 5)
        })
        card.addView(inner)
        container.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(context, 12)
        })
        return inner
    }

    fun clear(container: LinearLayout) { container.removeAllViews() }
}
