package com.example.security

object CredentialRedactor {
    private val bearerRegex = Regex("(?i)(bearer\\s+)[A-Za-z0-9._~+/=-]+")
    private val tokenParamRegex = Regex("(?i)(token|api_key|apikey|secret|password|authorization)=([^&\\s]+)")

    fun redact(input: String): String {
        if (input.isBlank()) return input
        var sanitized = bearerRegex.replace(input, "$1[REDACTED]")
        sanitized = tokenParamRegex.replace(sanitized, "$1=[REDACTED]")
        return sanitized
    }
}
