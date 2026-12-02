package com.example

import com.example.data.remote.BackendClientFactory
import com.example.security.CredentialRedactor
import com.example.sms.SmsEncodingUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsEncodingAndSecurityTest {

    @Test
    fun `normalizeRecipient formats Bangladesh local and E164 numbers`() {
        assertEquals("+8801612345678", SmsEncodingUtil.normalizeRecipient("01612345678"))
        assertEquals("+8801712345678", SmsEncodingUtil.normalizeRecipient("8801712345678"))
        assertEquals("+8801812345678", SmsEncodingUtil.normalizeRecipient("+88018-1234-5678"))
        assertNull(SmsEncodingUtil.normalizeRecipient("123"))
        assertNull(SmsEncodingUtil.normalizeRecipient(""))
    }

    @Test
    fun `parseRecipients deduplicates mixed list`() {
        val parsed = SmsEncodingUtil.parseRecipients("01612345678, +8801612345678\n01711112222; bad")
        assertEquals(listOf("+8801612345678", "+8801711112222"), parsed)
    }

    @Test
    fun `analyzeMessagePure detects GSM-7 vs Bangla Unicode segmentation`() {
        val gsmShort = SmsEncodingUtil.analyzeMessagePure("Dot.Solution OTP: 482910")
        assertFalse(gsmShort.isUnicode)
        assertEquals(1, gsmShort.partCount)

        val gsmMulti = SmsEncodingUtil.analyzeMessagePure("A".repeat(161))
        assertFalse(gsmMulti.isUnicode)
        assertEquals(2, gsmMulti.partCount)

        val banglaShort = SmsEncodingUtil.analyzeMessagePure("আপনার ওটিপি কোড: ৪৮২৯")
        assertTrue(banglaShort.isUnicode)
        assertEquals(1, banglaShort.partCount)

        val banglaMulti = SmsEncodingUtil.analyzeMessagePure("ক".repeat(71))
        assertTrue(banglaMulti.isUnicode)
        assertEquals(2, banglaMulti.partCount)
    }

    @Test
    fun `normalizeAndValidateHttpsUrl rejects cleartext HTTP`() {
        assertNull(BackendClientFactory.normalizeAndValidateHttpsUrl("http://sms.dot.bd/api"))
        assertNull(BackendClientFactory.normalizeAndValidateHttpsUrl("ftp://sms.dot.bd"))
        assertNull(BackendClientFactory.normalizeAndValidateHttpsUrl(""))
        assertNotNull(BackendClientFactory.normalizeAndValidateHttpsUrl("https://sms.dot.bd/api"))
    }

    @Test
    fun `CredentialRedactor masks bearer tokens and query secrets`() {
        val raw = "Authorization: Bearer secret_abc_12345 failed on ?token=mysecret99"
        val redacted = CredentialRedactor.redact(raw)
        assertFalse(redacted.contains("secret_abc_12345"))
        assertFalse(redacted.contains("mysecret99"))
        assertTrue(redacted.contains("[REDACTED]"))
    }
}
