package com.chandyou.downloadman.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinSecurityTest {

    @Test
    fun pinHashing_verifiesMatchingAndRejectsMismatches() {
        val hash4A = PinSecurityHelper.hashPin("2468")
        val hash4B = PinSecurityHelper.hashPin("2468")
        assertNotEquals("Salts must be random per hash", hash4A, hash4B)
        assertTrue(PinSecurityHelper.verifyPin("2468", hash4A))
        assertTrue(PinSecurityHelper.verifyPin("2468", hash4B))
        assertFalse(PinSecurityHelper.verifyPin("2469", hash4A))
        assertFalse(PinSecurityHelper.verifyPin("", hash4A))
        assertFalse(PinSecurityHelper.verifyPin("2468", "invalid_format"))

        val hash6 = PinSecurityHelper.hashPin("907135")
        assertTrue(PinSecurityHelper.verifyPin("907135", hash6))
        assertFalse(PinSecurityHelper.verifyPin("907136", hash6))
    }

    @Test
    fun pinFormat_validatesExactDigitLength() {
        assertTrue(PinSecurityHelper.isValidPinFormat("1234", 4))
        assertFalse(PinSecurityHelper.isValidPinFormat("123", 4))
        assertFalse(PinSecurityHelper.isValidPinFormat("12a4", 4))
        assertTrue(PinSecurityHelper.isValidPinFormat("654321", 6))
        assertFalse(PinSecurityHelper.isValidPinFormat("1234", 6))
    }

    @Test
    fun shouldRelockAfterStop_respectsTimeoutAndPipAndDisabledStates() {
        assertFalse(
            PinSecurityHelper.shouldRelockAfterStop(
                lockEnabled = false,
                lastStoppedAtMs = 1_000L,
                nowMs = 999_000L,
                timeoutMs = 0L,
                isInPipMode = false
            )
        )
        assertFalse(
            PinSecurityHelper.shouldRelockAfterStop(
                lockEnabled = true,
                lastStoppedAtMs = 1_000L,
                nowMs = 999_000L,
                timeoutMs = 0L,
                isInPipMode = true
            )
        )
        assertTrue(
            PinSecurityHelper.shouldRelockAfterStop(
                lockEnabled = true,
                lastStoppedAtMs = 5_000L,
                nowMs = 5_050L,
                timeoutMs = 0L,
                isInPipMode = false
            )
        )
        assertFalse(
            PinSecurityHelper.shouldRelockAfterStop(
                lockEnabled = true,
                lastStoppedAtMs = 10_000L,
                nowMs = 590_000L,
                timeoutMs = 600_000L,
                isInPipMode = false
            )
        )
        assertTrue(
            PinSecurityHelper.shouldRelockAfterStop(
                lockEnabled = true,
                lastStoppedAtMs = 10_000L,
                nowMs = 610_000L,
                timeoutMs = 600_000L,
                isInPipMode = false
            )
        )
        assertEquals(600_000L, 10L * 60_000L)
    }

    @Test
    fun pinLockout_appliesExponentialCooldownAfterMaxAttempts() {
        assertEquals(0L, PinSecurityHelper.computeLockoutUntilMs(4, 1_000L))
        assertEquals(31_000L, PinSecurityHelper.computeLockoutUntilMs(5, 1_000L))
        assertEquals(61_000L, PinSecurityHelper.computeLockoutUntilMs(6, 1_000L))
        assertEquals(301_000L, PinSecurityHelper.computeLockoutUntilMs(12, 1_000L))
        assertTrue(PinSecurityHelper.isLockedOut(31_000L, 10_000L))
        assertFalse(PinSecurityHelper.isLockedOut(31_000L, 31_000L))
        assertTrue(PinSecurityHelper.hashPin("1234").startsWith("v2$"))
    }
}
