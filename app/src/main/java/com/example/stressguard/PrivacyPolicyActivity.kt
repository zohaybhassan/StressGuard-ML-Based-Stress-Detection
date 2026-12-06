package com.example.stressguard

import android.os.Bundle
import android.text.Html
import android.text.method.LinkMovementMethod
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.stressguard.ui.fitSystemBars

/** Offline privacy disclosure, also used by Health Connect's permission rationale entry point. */
class PrivacyPolicyActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val policy = assets.open("privacy-policy.html").bufferedReader().use { it.readText() }
            .substringAfter("<main>").substringBefore("</main>")
        val scroll = ScrollView(this)
        scroll.addView(TextView(this).apply {
            text = Html.fromHtml(policy, Html.FROM_HTML_MODE_LEGACY)
            textSize = 16f
            movementMethod = LinkMovementMethod.getInstance()
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        })
        setContentView(scroll)
        fitSystemBars(top = scroll)
    }
}
