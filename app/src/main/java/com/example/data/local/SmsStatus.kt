package com.example.data.local

enum class SmsStatus {
    PENDING,
    SENDING,
    SENT,
    DELIVERED,
    FAILED,
    CANCELLED
}

enum class LogSeverity {
    INFO,
    WARNING,
    ERROR,
    SECURITY
}
