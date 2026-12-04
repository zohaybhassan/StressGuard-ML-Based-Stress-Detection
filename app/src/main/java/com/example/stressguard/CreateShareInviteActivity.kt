package com.example.stressguard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stressguard.data.SharingRepository
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

/** Creates an email-bound invitation, then lets the owner send it through WhatsApp or any app. */
class CreateShareInviteActivity : AppCompatActivity() {
    private lateinit var content: LinearLayout
    private lateinit var email: TextInputEditText
    private lateinit var relationship: Spinner
    private lateinit var duration: Spinner
    private lateinit var create: MaterialButton
    private var link: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        link = savedInstanceState?.getString(STATE_LINK)
        content = SharingViews.screen(this, "Invite someone")
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_LINK, link)
        super.onSaveInstanceState(outState)
    }

    private fun render() {
        SharingViews.clear(content)
        SharingViews.heading(content, "Give someone a view of your dashboard")
        SharingViews.paragraph(content, "They can see your synced readings, seven-day trend, and recorded alerts. They cannot change your data.")

        if (link != null) {
            SharingViews.card(content, "Invitation ready", "Send this private link to the person whose email you entered. It expires after 48 hours and is only shown here once.")
            SharingViews.button(content, "Share invite via WhatsApp or another app", ::share)
            SharingViews.button(content, "Copy link", ::copy)
            SharingViews.button(content, "Done", ::finish)
            return
        }

        val emailField = TextInputLayout(this).apply { hint = "Recipient email" }
        email = TextInputEditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        emailField.addView(email)
        content.addView(emailField, LinearLayout.LayoutParams(-1, -2).apply { topMargin = SharingViews.dp(this@CreateShareInviteActivity, 24) })

        SharingViews.paragraph(content, "Relationship")
        relationship = spinner(listOf("Family or caregiver", "Clinician"))
        SharingViews.paragraph(content, "Access after acceptance")
        duration = spinner(listOf("7 days", "30 days"))
        SharingViews.paragraph(content, "The invitation expires in 48 hours and works only for the confirmed email above. You can revoke access at any time. The clinician label does not verify professional identity.")
        create = SharingViews.button(content, "Create invite link") { createInvite(emailField) }
    }

    private fun spinner(values: List<String>): Spinner = Spinner(this).also { spinner ->
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, values)
        spinner.minimumHeight = SharingViews.dp(this, 48)
        content.addView(spinner, LinearLayout.LayoutParams(-1, -2))
    }

    private fun createInvite(emailField: TextInputLayout) {
        val recipient = email.text?.toString().orEmpty()
        if (recipient.isBlank()) {
            emailField.error = "Enter the recipient's email"
            return
        }
        emailField.error = null
        create.isEnabled = false
        create.text = "Creating…"
        lifecycleScope.launch {
            val result = runCatching {
                SharingRepository.createInvite(
                    recipient,
                    if (relationship.selectedItemPosition == 1) "clinician" else "family",
                    if (duration.selectedItemPosition == 1) 30 else 7,
                )
            }
            result.onSuccess { link = it; render() }.onFailure {
                create.isEnabled = true
                create.text = "Create invite link"
                emailField.error = it.message?.takeIf { message -> message.startsWith("Enter") }
                if (emailField.error == null) {
                    SharingViews.paragraph(content, "Could not create the invitation. Check your connection and try again.")
                }
            }
        }
    }

    private fun share() {
        val inviteUrl = link ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "I've invited you to view my StressGuard wellness dashboard. Sign in with the email I invited; no smartwatch is needed.\n$inviteUrl")
        }
        startActivity(Intent.createChooser(send, "Send StressGuard invitation"))
    }

    private fun copy() {
        val inviteUrl = link ?: return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("StressGuard invitation", inviteUrl))
        SharingViews.paragraph(content, "Link copied. Send it directly to the invited person.")
    }

    companion object { private const val STATE_LINK = "created_invite_link" }
}
