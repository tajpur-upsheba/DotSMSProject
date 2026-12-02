package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sms_queue")
data class SmsMessageEntity(
    @PrimaryKey val messageId: String,
    val recipient: String,
    val body: String,
    val status: SmsStatus,
    val source: String,
    val subscriptionId: Int,
    val simLabel: String,
    val isUnicode: Boolean,
    val totalParts: Int,
    val sentParts: Int = 0,
    val deliveredParts: Int = 0,
    val errorCode: Int? = null,
    val errorMessage: String? = null,
    val reportedToServer: Boolean = false,
    val reportAttempts: Int = 0,
    val dayKey: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val severity: LogSeverity,
    val category: String,
    val message: String
)
