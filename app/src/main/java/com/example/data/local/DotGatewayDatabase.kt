package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class GatewayTypeConverters {
    @TypeConverter
    fun fromSmsStatus(status: SmsStatus): String = status.name

    @TypeConverter
    fun toSmsStatus(raw: String): SmsStatus = SmsStatus.valueOf(raw)

    @TypeConverter
    fun fromLogSeverity(severity: LogSeverity): String = severity.name

    @TypeConverter
    fun toLogSeverity(raw: String): LogSeverity = LogSeverity.valueOf(raw)
}

@Database(
    entities = [SmsMessageEntity::class, AuditLogEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(GatewayTypeConverters::class)
abstract class DotGatewayDatabase : RoomDatabase() {
    abstract fun smsQueueDao(): SmsQueueDao
    abstract fun auditLogDao(): AuditLogDao

    companion object {
        fun build(context: Context): DotGatewayDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                DotGatewayDatabase::class.java,
                "dot_sms_gateway.db"
            ).build()
        }
    }
}
