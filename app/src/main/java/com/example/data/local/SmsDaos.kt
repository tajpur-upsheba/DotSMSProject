package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsQueueDao {
    @Query("SELECT * FROM sms_queue ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SmsMessageEntity>>

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status IN ('SENT', 'DELIVERED')")
    fun observeTotalSentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = 'DELIVERED'")
    fun observeDeliveredCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = 'FAILED'")
    fun observeFailedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status IN ('PENDING', 'SENDING')")
    fun observePendingCount(): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM sms_queue WHERE dayKey = :dayKey AND status IN ('SENDING', 'SENT', 'DELIVERED')"
    )
    fun observeSentTodayCount(dayKey: String): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM sms_queue WHERE dayKey = :dayKey AND status IN ('SENDING', 'SENT', 'DELIVERED')"
    )
    suspend fun getSentTodayCount(dayKey: String): Int

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status IN ('PENDING', 'SENDING')")
    suspend fun getPendingCountSync(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(items: List<SmsMessageEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOneIgnore(item: SmsMessageEntity): Long

    @Query("SELECT * FROM sms_queue WHERE messageId = :messageId LIMIT 1")
    suspend fun getById(messageId: String): SmsMessageEntity?

    @Query("SELECT * FROM sms_queue WHERE status = 'PENDING' ORDER BY createdAt ASC LIMIT 1")
    suspend fun findOldestPending(): SmsMessageEntity?

    @Query("UPDATE sms_queue SET status = 'SENDING', updatedAt = :now WHERE messageId = :messageId AND status = 'PENDING'")
    suspend fun markSendingIfPending(messageId: String, now: Long): Int

    @Transaction
    suspend fun claimNextPending(now: Long): SmsMessageEntity? {
        val next = findOldestPending() ?: return null
        val rows = markSendingIfPending(next.messageId, now)
        return if (rows == 1) next.copy(status = SmsStatus.SENDING, updatedAt = now) else null
    }

    @Transaction
    suspend fun recordPartSentSuccess(messageId: String, now: Long) {
        val current = getById(messageId) ?: return
        if (current.status == SmsStatus.FAILED || current.status == SmsStatus.CANCELLED) return
        val newSentParts = (current.sentParts + 1).coerceAtMost(current.totalParts)
        val newStatus = if (newSentParts >= current.totalParts && current.status == SmsStatus.SENDING) {
            SmsStatus.SENT
        } else {
            current.status
        }
        updatePartProgress(
            messageId = messageId,
            sentParts = newSentParts,
            deliveredParts = current.deliveredParts,
            status = newStatus,
            reportedToServer = if (newStatus == SmsStatus.SENT) false else current.reportedToServer,
            now = now
        )
    }

    @Transaction
    suspend fun recordPartDeliveredSuccess(messageId: String, now: Long) {
        val current = getById(messageId) ?: return
        if (current.status == SmsStatus.FAILED || current.status == SmsStatus.CANCELLED) return
        val newDelivered = (current.deliveredParts + 1).coerceAtMost(current.totalParts)
        val newStatus = if (newDelivered >= current.totalParts) {
            SmsStatus.DELIVERED
        } else {
            current.status
        }
        updatePartProgress(
            messageId = messageId,
            sentParts = maxOf(current.sentParts, newDelivered),
            deliveredParts = newDelivered,
            status = newStatus,
            reportedToServer = if (newStatus == SmsStatus.DELIVERED) false else current.reportedToServer,
            now = now
        )
    }

    @Query(
        "UPDATE sms_queue SET sentParts = :sentParts, deliveredParts = :deliveredParts, status = :status, reportedToServer = :reportedToServer, updatedAt = :now WHERE messageId = :messageId"
    )
    suspend fun updatePartProgress(
        messageId: String,
        sentParts: Int,
        deliveredParts: Int,
        status: SmsStatus,
        reportedToServer: Boolean,
        now: Long
    )

    @Query(
        "UPDATE sms_queue SET status = 'FAILED', errorCode = :errorCode, errorMessage = :errorMessage, reportedToServer = 0, updatedAt = :now WHERE messageId = :messageId"
    )
    suspend fun markFailed(messageId: String, errorCode: Int?, errorMessage: String, now: Long)

    @Query(
        "UPDATE sms_queue SET status = 'PENDING', sentParts = 0, deliveredParts = 0, errorCode = NULL, errorMessage = NULL, reportedToServer = 0, updatedAt = :now WHERE messageId = :messageId AND status = 'FAILED'"
    )
    suspend fun resetFailedForManualRetry(messageId: String, now: Long): Int

    @Query(
        "UPDATE sms_queue SET status = 'CANCELLED', updatedAt = :now WHERE messageId = :messageId AND status = 'PENDING'"
    )
    suspend fun cancelPending(messageId: String, now: Long): Int

    @Query(
        "SELECT * FROM sms_queue WHERE source = 'API' AND reportedToServer = 0 AND status IN ('SENT', 'DELIVERED', 'FAILED') AND reportAttempts < 5 ORDER BY updatedAt ASC LIMIT 25"
    )
    suspend fun getUnreportedResults(): List<SmsMessageEntity>

    @Query("UPDATE sms_queue SET reportedToServer = 1, updatedAt = :now WHERE messageId = :messageId")
    suspend fun markReported(messageId: String, now: Long)

    @Query("UPDATE sms_queue SET reportAttempts = reportAttempts + 1, updatedAt = :now WHERE messageId = :messageId")
    suspend fun incrementReportAttempts(messageId: String, now: Long)

    @Query("DELETE FROM sms_queue WHERE status IN ('SENT', 'DELIVERED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}

@Dao
interface AuditLogDao {
    @Insert
    suspend fun insert(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 250): Flow<List<AuditLogEntity>>

    @Query("DELETE FROM audit_logs")
    suspend fun clearAll()
}
