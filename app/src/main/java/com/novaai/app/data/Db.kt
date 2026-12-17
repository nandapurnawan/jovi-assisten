package com.novaai.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Delete
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // user | assistant | system-note
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "activity")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "tool_runs")
data class ToolRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolId: String,
    val detail: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val atMillis: Long,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val text: String,
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val filePath: String,
    val durationMs: Long = 0,
    val transcript: String = "",
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "skill_runs")
data class SkillRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val skillId: String,
    val detail: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Notifikasi yang lolos saringan lokal (OTP tidak pernah disimpan). category = nama NotifCategory. */
@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val app: String,
    val title: String,
    val text: String,
    val category: String,
    val atMillis: Long = System.currentTimeMillis(),
)

/** Hasil "Baca Layar Ini" yang disimpan lokal atas tindakan pengguna. */
@Entity(tableName = "screen_scans")
data class ScreenScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val source: String = "layar",
    val atMillis: Long = System.currentTimeMillis(),
)

@Dao
interface NovaDao {
    @Query("SELECT * FROM chat_messages ORDER BY id ASC")
    fun allChat(): List<ChatMessageEntity>
    @Insert fun insertChat(m: ChatMessageEntity): Long
    @Query("DELETE FROM chat_messages") fun clearChat()

    @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
    fun allMemories(): List<MemoryEntity>
    @Insert fun insertMemory(m: MemoryEntity): Long
    @Update fun updateMemory(m: MemoryEntity)
    @Delete fun deleteMemory(m: MemoryEntity)
    @Query("DELETE FROM memories") fun clearMemories()

    @Query("SELECT * FROM notes ORDER BY id DESC")
    fun allNotes(): List<NoteEntity>
    @Insert fun insertNote(n: NoteEntity): Long
    @Delete fun deleteNote(n: NoteEntity)
    @Query("DELETE FROM notes") fun clearNotes()

    @Query("SELECT * FROM activity ORDER BY id DESC LIMIT 50")
    fun recentActivity(): List<ActivityEntity>
    @Insert fun insertActivity(a: ActivityEntity): Long
    @Query("DELETE FROM activity") fun clearActivity()

    @Query("SELECT * FROM tool_runs ORDER BY id DESC LIMIT 50")
    fun recentToolRuns(): List<ToolRunEntity>
    @Insert fun insertToolRun(t: ToolRunEntity): Long
    @Query("DELETE FROM tool_runs") fun clearToolRuns()

    @Query("SELECT * FROM reminders WHERE atMillis > :now ORDER BY atMillis ASC")
    fun upcomingReminders(now: Long): List<ReminderEntity>
    @Insert fun insertReminder(r: ReminderEntity): Long
    @Delete fun deleteReminder(r: ReminderEntity)
    @Query("DELETE FROM reminders") fun clearReminders()

    @Query("SELECT * FROM documents ORDER BY id DESC")
    fun allDocuments(): List<DocumentEntity>
    @Insert fun insertDocument(d: DocumentEntity): Long
    @Update fun updateDocument(d: DocumentEntity)
    @Delete fun deleteDocument(d: DocumentEntity)
    @Query("DELETE FROM documents") fun clearDocuments()

    @Query("SELECT * FROM recordings ORDER BY id DESC")
    fun allRecordings(): List<RecordingEntity>
    @Insert fun insertRecording(r: RecordingEntity): Long
    @Update fun updateRecording(r: RecordingEntity)
    @Delete fun deleteRecording(r: RecordingEntity)
    @Query("DELETE FROM recordings") fun clearRecordings()

    @Query("SELECT * FROM skill_runs ORDER BY id DESC LIMIT 50")
    fun recentSkillRuns(): List<SkillRunEntity>
    @Insert fun insertSkillRun(r: SkillRunEntity): Long
    @Query("DELETE FROM skill_runs") fun clearSkillRuns()

    // ---- v6 notifikasi tersimpan ----
    @Insert fun insertNotification(n: NotificationEntity): Long
    /** Hari ini: mulai awal hari (startOfDay) sampai sekarang, terbaru dulu. */
    @Query("SELECT * FROM notifications WHERE atMillis >= :startOfDay ORDER BY atMillis DESC")
    fun notificationsToday(startOfDay: Long): List<NotificationEntity>
    @Query("SELECT * FROM notifications WHERE atMillis >= :start AND atMillis < :end ORDER BY atMillis DESC")
    fun notificationsToday(start: Long, end: Long): List<NotificationEntity>
    @Query("SELECT * FROM notifications ORDER BY atMillis DESC LIMIT 100")
    fun recentNotifications(): List<NotificationEntity>
    @Query("SELECT * FROM notifications ORDER BY atMillis DESC LIMIT :limit")
    fun recentNotifications(limit: Int): List<NotificationEntity>
    @Delete fun deleteNotification(n: NotificationEntity)
    @Query("DELETE FROM notifications WHERE atMillis < :before") fun deleteNotificationsBefore(before: Long)
    @Query("DELETE FROM notifications") fun clearNotifications()

    // ---- v6 hasil baca layar ----
    @Insert fun insertScreenScan(s: ScreenScanEntity): Long
    @Query("SELECT * FROM screen_scans ORDER BY atMillis DESC LIMIT 1")
    fun latestScreenScan(): ScreenScanEntity?
    @Query("SELECT * FROM screen_scans ORDER BY atMillis DESC LIMIT 20")
    fun recentScreenScans(): List<ScreenScanEntity>
    @Query("SELECT * FROM screen_scans ORDER BY atMillis DESC LIMIT :limit")
    fun recentScreenScans(limit: Int): List<ScreenScanEntity>
    @Delete fun deleteScreenScan(s: ScreenScanEntity)
    @Query("DELETE FROM screen_scans WHERE atMillis < :before") fun deleteScreenScansBefore(before: Long)
    @Query("DELETE FROM screen_scans") fun clearScreenScans()
}

@Database(
    entities = [ChatMessageEntity::class, MemoryEntity::class, NoteEntity::class, ActivityEntity::class, ToolRunEntity::class,
        ReminderEntity::class, DocumentEntity::class, RecordingEntity::class, SkillRunEntity::class,
        NotificationEntity::class, ScreenScanEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun dao(): NovaDao
    companion object {
        /** v1 -> v2: tabel baru saja, data lama utuh. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, `atMillis` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `text` TEXT NOT NULL, `summary` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `recordings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `filePath` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `transcript` TEXT NOT NULL, `summary` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `skill_runs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `skillId` TEXT NOT NULL, `detail` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
            }
        }
        /** v2 -> v3: tabel notifikasi & hasil baca layar baru saja, data lama utuh. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `notifications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `app` TEXT NOT NULL, `title` TEXT NOT NULL, `text` TEXT NOT NULL, `category` TEXT NOT NULL, `atMillis` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `screen_scans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, `source` TEXT NOT NULL, `atMillis` INTEGER NOT NULL)")
            }
        }
        @Volatile private var instance: NovaDatabase? = null
        fun get(context: Context): NovaDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, NovaDatabase::class.java, "nova.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}
