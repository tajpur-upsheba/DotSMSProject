package com.example.sms

import android.telephony.SmsMessage

data class SmsSegmentAnalysis(
    val characterCount: Int,
    val partCount: Int,
    val isUnicode: Boolean
)

object SmsEncodingUtil {

    private val e164Regex = Regex("^\\+[1-9]\\d{6,14}$")
    private val bdLocalRegex = Regex("^01[3-9]\\d{8}$")
    private val bdWithoutPlusRegex = Regex("^8801[3-9]\\d{8}$")

    fun normalizeRecipient(raw: String): String? {
        val cleaned = raw.trim().replace(Regex("[\\s\\-()]"), "")
        if (cleaned.isEmpty()) return null
        return when {
            bdLocalRegex.matches(cleaned) -> "+88$cleaned"
            bdWithoutPlusRegex.matches(cleaned) -> "+$cleaned"
            e164Regex.matches(cleaned) -> cleaned
            else -> null
        }
    }

    fun parseRecipients(rawInput: String): List<String> {
        return rawInput
            .split(',', ';', '\n', '\r')
            .mapNotNull { normalizeRecipient(it) }
            .distinct()
    }

    fun analyzeMessage(text: String): SmsSegmentAnalysis {
        if (text.isEmpty()) {
            return SmsSegmentAnalysis(characterCount = 0, partCount = 0, isUnicode = false)
        }
        return try {
            val metrics = SmsMessage.calculateLength(text, false)
            val partCount = metrics[0].coerceAtLeast(1)
            val codeUnitSize = metrics[3]
            val isUnicode = codeUnitSize != SmsMessage.ENCODING_7BIT
            SmsSegmentAnalysis(
                characterCount = text.length,
                partCount = partCount,
                isUnicode = isUnicode
            )
        } catch (_: Throwable) {
            analyzeMessagePure(text)
        }
    }

    internal fun analyzeMessagePure(text: String): SmsSegmentAnalysis {
        if (text.isEmpty()) return SmsSegmentAnalysis(0, 0, false)
        val isUnicode = text.any { ch -> ch.code > 127 && ch !in gsmExtendedChars }
        val limitSingle = if (isUnicode) 70 else 160
        val limitMulti = if (isUnicode) 67 else 153
        val len = text.length
        val parts = if (len <= limitSingle) 1 else ((len + limitMulti - 1) / limitMulti)
        return SmsSegmentAnalysis(len, parts, isUnicode)
    }

    private val gsmExtendedChars = setOf(
        '\u000C', '^', '{', '}', '\\', '[', '~', ']', '|', '€',
        '£', '$', '¥', 'è', 'é', 'ù', 'ì', 'ò', 'Ç', 'Ø', 'ø',
        'Å', 'å', 'Δ', '_', 'Φ', 'Γ', 'Λ', 'Ω', 'Π', 'Ψ', 'Σ',
        'Θ', 'Ξ', 'Æ', 'æ', 'ß', 'É', '¤', '¡', 'Ä', 'Ö', 'Ñ',
        'Ü', '§', '¿', 'ä', 'ö', 'ñ', 'ü', 'à'
    )
}
