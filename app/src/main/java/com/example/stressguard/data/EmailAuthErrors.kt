package com.example.stressguard.data

/** Only allow-listed, local messages may reach an authentication screen. */
internal object EmailAuthErrors {
    fun describe(message: String?, signingUp: Boolean): String {
        val text = message.orEmpty().lowercase()
        return when {
            text.contains("already registered") || text.contains("already been registered") ||
                text.contains("user already exists") ->
                "That email already has an account. Try signing in instead."
            text.contains("invalid login credentials") || text.contains("invalid_credentials") ->
                "Email or password is incorrect."
            text.contains("email not confirmed") ->
                "Check your inbox and confirm your email address first."
            text.contains("password") && text.contains("least") ->
                "Password must be at least ${CredentialRules.MIN_PASSWORD_LENGTH} characters."
            text.contains("rate limit") || text.contains("too many") ->
                "Too many attempts. Wait a minute and try again."
            text.contains("unable to resolve host") || text.contains("timeout") ||
                text.contains("failed to connect") ->
                "No connection. Check your network and try again."
            else -> {
                val action = if (signingUp) "create the account" else "sign in"
                "Could not $action. Please try again."
            }
        }
    }
}
