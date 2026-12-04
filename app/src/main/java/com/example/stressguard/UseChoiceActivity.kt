package com.example.stressguard

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** A new account can view a share without being forced through watch profile setup. */
class UseChoiceActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = SharingViews.screen(this, "Welcome to StressGuard", back = false)
        SharingViews.heading(content, "How would you like to use the app?")
        SharingViews.paragraph(content, "You can change this later. Viewing another person's shared dashboard does not require a smartwatch.")
        SharingViews.card(content, "View a shared dashboard", "See stress and wellness readings someone has chosen to share with you.")
        SharingViews.button(content, "View shared dashboards") {
            SessionManager.setViewerHome(this, true)
            startActivity(Intent(this, SharingActivity::class.java))
            finish()
        }
        SharingViews.card(content, "Track my stress", "Connect your own readings and use the personal dashboard, trends, and alerts.")
        SharingViews.button(content, "Set up tracking") {
            SessionManager.setViewerHome(this, false)
            startActivity(Intent(this, ProfileSetupActivity::class.java))
            finish()
        }
    }
}
