package com.bekode.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mode: String,
    val durationSec: Double,
    val width: Int,
    val height: Int,
    val fps: Int,
    val sourceVideoPath: String?,
    val compositionPath: String,
    val activeStyleId: String?,
    val coverKey: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "sessions", indices = [Index("projectId")])
data class SessionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val activeGoal: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "messages", indices = [Index("sessionId")])
data class MessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val text: String,
    val toolCallsJson: String,
    val toolCallId: String?,
    val toolName: String?,
    val isError: Boolean,
    val thinking: String = "",
    val thinkingMs: Long = 0,
    val outputTokens: Int = 0,
    val imagesJson: String = "[]",
    val turnId: String? = null,
    val createdAt: Long,
)

@Entity(tableName = "checkpoints", indices = [Index("sessionId")])
data class CheckpointEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val projectId: String,
    val turnId: String,
    val relPath: String,
    val contentBefore: String,
    val existedBefore: Boolean,
    val createdAt: Long,
)

@Entity(tableName = "styles")
data class StyleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subtitle: String,
    val paletteJson: String,
    val typography: String,
    val captionStyle: String,
    val pacingLabel: String,
    val motionTag: String,
    val energyTag: String,
    val avgCutSec: Double,
    val matchScore: Int,
    val skillPath: String?,
    val isUserCreated: Boolean,
    val createdAt: Long,
)

@Entity(tableName = "transcripts", indices = [Index("projectId")])
data class TranscriptEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val language: String,
    val durationSec: Double,
    val fullText: String,
    val wordsJson: String,
    val engine: String,
    val createdAt: Long,
)

@Entity(tableName = "assets", indices = [Index("projectId")])
data class AssetEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val relativePath: String,
    val kind: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAt: Long,
)

@Dao
interface HarnessDao {
    // Projects
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun projectsFlow(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun project(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("UPDATE projects SET activeStyleId = :styleId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setProjectStyle(id: String, styleId: String?, updatedAt: Long)

    @Query("UPDATE projects SET durationSec = :durationSec, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setProjectDuration(id: String, durationSec: Double, updatedAt: Long)

    @Query("UPDATE projects SET sourceVideoPath = :path, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setProjectSourceVideo(id: String, path: String?, updatedAt: Long)

    @Delete
    suspend fun deleteProject(project: ProjectEntity)

    // Sessions & Messages
    @Query("SELECT * FROM sessions WHERE projectId = :projectId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun sessionForProject(projectId: String): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: SessionEntity)

    @Query("UPDATE sessions SET activeGoal = :goal, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setSessionGoal(id: String, goal: String?, updatedAt: Long)

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, rowid ASC")
    fun messagesFlow(sessionId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, rowid ASC")
    suspend fun messages(sessionId: String): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity)

    @Query("DELETE FROM messages WHERE sessionId = :sessionId")
    suspend fun clearMessages(sessionId: String)

    // Checkpoints
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCheckpoint(checkpoint: CheckpointEntity)

    @Query("SELECT * FROM checkpoints WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 1")
    suspend fun latestCheckpoint(projectId: String): CheckpointEntity?

    @Query("DELETE FROM checkpoints WHERE id = :id")
    suspend fun deleteCheckpoint(id: String)

    // Styles
    @Query("SELECT * FROM styles ORDER BY isUserCreated DESC, createdAt DESC")
    fun stylesFlow(): Flow<List<StyleEntity>>

    @Query("SELECT * FROM styles WHERE id = :id")
    suspend fun style(id: String): StyleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStyle(style: StyleEntity)

    @Query("DELETE FROM styles WHERE id = :id")
    suspend fun deleteStyle(id: String)

    // Transcripts
    @Query("SELECT * FROM transcripts WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 1")
    fun latestTranscriptFlow(projectId: String): Flow<TranscriptEntity?>

    @Query("SELECT * FROM transcripts WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 1")
    suspend fun latestTranscript(projectId: String): TranscriptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranscript(transcript: TranscriptEntity)

    // Assets
    @Query("SELECT * FROM assets WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun assetsFlow(projectId: String): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets ORDER BY createdAt DESC")
    fun allAssetsFlow(): Flow<List<AssetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAsset(asset: AssetEntity)

    @Query("DELETE FROM assets WHERE id = :id")
    suspend fun deleteAsset(id: String)
}

@Database(
    entities = [
        ProjectEntity::class,
        SessionEntity::class,
        MessageEntity::class,
        CheckpointEntity::class,
        StyleEntity::class,
        TranscriptEntity::class,
        AssetEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): HarnessDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mpifor.db",
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
    }
}
