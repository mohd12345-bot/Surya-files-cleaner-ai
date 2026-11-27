package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scan_reports")
data class ScanReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val beforeUsedBytes: Long,
    val afterUsedBytes: Long,
    val freedBytes: Long,
    val filesCleanedCount: Int,
    val summaryLabel: String
)

@Entity(tableName = "file_hash_cache")
data class FileHashCacheEntity(
    @PrimaryKey val uriString: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val sha256: String,
    val dHash: Long?,
    val sharpnessScore: Double,
    val width: Int,
    val height: Int
)

@Entity(tableName = "contact_backups")
data class ContactBackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val createdAt: Long,
    val contactCount: Int,
    val description: String,
    val payloadJson: String
)

@Entity(tableName = "protected_folders")
data class ProtectedFolderEntity(
    @PrimaryKey val uriOrPath: String,
    val displayName: String,
    val addedAt: Long
)

@Entity(tableName = "trash_records")
data class TrashRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val originalName: String,
    val originalLocation: String,
    val trashFilePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val deletedAt: Long,
    val canRestoreToOriginalPath: Boolean
)

@Dao
interface CleanerDao {
    @Query("SELECT * FROM scan_reports ORDER BY timestamp DESC LIMIT 30")
    fun getRecentReports(): Flow<List<ScanReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: ScanReportEntity)

    @Query("SELECT * FROM file_hash_cache WHERE uriString = :uri LIMIT 1")
    suspend fun getCachedHash(uri: String): FileHashCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHash(entry: FileHashCacheEntity)

    @Query("DELETE FROM file_hash_cache")
    suspend fun clearHashCache()

    @Query("SELECT * FROM contact_backups ORDER BY createdAt DESC")
    fun getContactBackups(): Flow<List<ContactBackupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContactBackup(backup: ContactBackupEntity): Long

    @Query("SELECT * FROM protected_folders ORDER BY addedAt DESC")
    fun getProtectedFolders(): Flow<List<ProtectedFolderEntity>>

    @Query("SELECT * FROM protected_folders")
    suspend fun getProtectedFoldersOnce(): List<ProtectedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProtectedFolder(folder: ProtectedFolderEntity)

    @Query("DELETE FROM protected_folders WHERE uriOrPath = :uriOrPath")
    suspend fun removeProtectedFolder(uriOrPath: String)

    @Query("SELECT * FROM trash_records ORDER BY deletedAt DESC")
    fun getTrashRecords(): Flow<List<TrashRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrashRecord(record: TrashRecordEntity): Long

    @Query("DELETE FROM trash_records WHERE id = :id")
    suspend fun deleteTrashRecord(id: Long)

    @Query("DELETE FROM trash_records")
    suspend fun clearTrashRecords()
}

@Database(
    entities = [
        ScanReportEntity::class,
        FileHashCacheEntity::class,
        ContactBackupEntity::class,
        ProtectedFolderEntity::class,
        TrashRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cleanerDao(): CleanerDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "smart_ai_cleaner_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
