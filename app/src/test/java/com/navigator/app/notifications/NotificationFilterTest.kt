package com.navigator.app.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {

    // ---- sensitive-code redaction ----

    @Test fun otpMessageIsRedacted() {
        val d = NotificationFilter.forDash("HDFCBK", "123456 is your OTP for the transaction")
        assertTrue(d.redacted)
        assertEquals("HDFCBK: Code received", d.text)
    }

    @Test fun verificationCodeIsRedacted() {
        assertTrue(NotificationFilter.looksSensitive("Google", "Your verification code is 482913"))
    }

    @Test fun oneTimePasswordSpellingsAreRedacted() {
        assertTrue(NotificationFilter.looksSensitive("Bank", "Use one-time password 7741 to log in"))
        assertTrue(NotificationFilter.looksSensitive("Bank", "One time code: 99120344"))
    }

    @Test fun codeWordInTitleStillCounts() {
        assertTrue(NotificationFilter.looksSensitive("OTP", "5521 valid for 10 minutes"))
    }

    @Test fun ordinaryMessageIsUntouched() {
        val d = NotificationFilter.forDash("Amma", "Reached home, call me")
        assertFalse(d.redacted)
        assertEquals("Amma: Reached home, call me", d.text)
    }

    @Test fun digitsAloneAreNotACode() {
        assertFalse(NotificationFilter.looksSensitive("Ravi", "Meet at 5:30, room 2048"))
    }

    @Test fun codeWordAloneIsNotACode() {
        assertFalse(NotificationFilter.looksSensitive("Ravi", "Did you get the verification email?"))
    }

    @Test fun wordsInsideOtherWordsDontCount() {
        // "pin" inside "spinning", "otp" inside "hotpot": no word boundary, no match.
        assertFalse(NotificationFilter.looksSensitive("Ravi", "spinning class at 6000 rpm hotpot"))
    }

    @Test fun blankTitleLeavesJustTheBody() {
        assertEquals("hello", NotificationFilter.forDash("", "hello").text)
        assertEquals("Code received", NotificationFilter.forDash("", "OTP 123456").text)
    }

    // ---- duplicate suppression ----

    @Test fun firstSightingIsNotADuplicate() {
        val d = NotificationFilter.Deduper(windowMs = 5_000)
        assertFalse(d.isDuplicate("wa|Amma|hi", 1_000))
    }

    @Test fun repeatInsideWindowIsADuplicate() {
        val d = NotificationFilter.Deduper(windowMs = 5_000)
        d.isDuplicate("wa|Amma|hi", 1_000)
        assertTrue(d.isDuplicate("wa|Amma|hi", 3_000))
    }

    @Test fun repeatAfterWindowIsNotADuplicate() {
        val d = NotificationFilter.Deduper(windowMs = 5_000)
        d.isDuplicate("wa|Amma|hi", 1_000)
        assertFalse(d.isDuplicate("wa|Amma|hi", 9_000))
    }

    @Test fun differentMessagesAreIndependent() {
        val d = NotificationFilter.Deduper(windowMs = 5_000)
        d.isDuplicate("wa|Amma|hi", 1_000)
        assertFalse(d.isDuplicate("wa|Amma|call me", 1_500))
    }

    @Test fun repeatsKeepTheWindowAliveFromTheLatestSighting() {
        val d = NotificationFilter.Deduper(windowMs = 5_000)
        d.isDuplicate("k", 0)
        assertTrue(d.isDuplicate("k", 4_000))
        // 8 s after the first sighting but only 4 s after the second.
        assertTrue(d.isDuplicate("k", 8_000))
    }

    @Test fun mapStaysBounded() {
        val d = NotificationFilter.Deduper(windowMs = 60_000, maxEntries = 3)
        for (i in 0 until 10) d.isDuplicate("k$i", i.toLong())
        // The oldest keys were evicted, so they read as new again.
        assertFalse(d.isDuplicate("k0", 20))
        // The newest is still remembered.
        assertTrue(d.isDuplicate("k9", 21))
    }
}
