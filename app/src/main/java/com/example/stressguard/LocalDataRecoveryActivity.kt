package com.example.stressguard

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stressguard.data.AuthRepository
import kotlinx.coroutines.launch

/** Only reached if an account change cannot safely clear the previous account's local data. */
class LocalDataRecoveryActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = TextView(this).apply {
            text = "We couldn't clear the previous account's local data. Retry to continue safely."
            textSize = 18f
        }
        val retry = Button(this).apply { text = "Retry" }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 80, 40, 40)
            addView(message)
            addView(retry)
        })
        retry.setOnClickListener {
            retry.isEnabled = false
            lifecycleScope.launch {
                val next = if (AuthRepository.currentUser == null) LoginActivity::class.java else
                    runCatching { PostAuthRouter.nextScreen(this@LocalDataRecoveryActivity) }.getOrNull()
                if (next == null || next == LocalDataRecoveryActivity::class.java) {
                    retry.isEnabled = true
                } else {
                    startActivity(Intent(this@LocalDataRecoveryActivity, next)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    finish()
                }
            }
        }
    }
}
