package com.example.stressguard.data

import org.junit.Assert.assertEquals
import org.junit.Test

class EmailAuthErrorsTest {
    @Test fun unknownBackendDetailsNeverReachTheUi() {
        listOf(null, "", "SQL private_table failed: token=secret", "PostgREST 500 trace=abc").forEach {
            assertEquals("Could not sign in. Please try again.", EmailAuthErrors.describe(it, false))
            assertEquals("Could not create the account. Please try again.", EmailAuthErrors.describe(it, true))
        }
    }

    @Test fun actionableNetworkAndRateLimitMessagesArePreserved() {
        assertEquals("No connection. Check your network and try again.",
            EmailAuthErrors.describe("Unable to resolve host private.internal", false))
        assertEquals("Too many attempts. Wait a minute and try again.",
            EmailAuthErrors.describe("rate limit exceeded for user@example.com", true))
    }
}
