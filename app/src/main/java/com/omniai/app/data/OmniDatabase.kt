package com.omniai.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class Conversation(
    @PrimaryKey val id: String,
    val title: String,
    val projectId: String?,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    indices = [Index("conversationId"), Index("createdAt")]
)
data class ChatMessage(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val createdAt: Long
)

@Entity(tableName = "projects")
data class Project(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long
)

@Entity(tableName = "generation_jobs")
data class GenerationJob(
    @PrimaryKey val conversationId: String,
    val status: String,
    val error: String?,
    val updatedAt: Long
)

@Dao
interface OmniDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<Conversation>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: String): Conversation?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveConversation(conversation: Conversation)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt")
    fun observeMessages(conversationId: String): Flow<List<ChatMessage>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt")
    suspend fun getMessages(conversationId: String): List<ChatMessage>

    @Insert
    suspend fun addMessage(message: ChatMessage)

    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun observeProjects(): Flow<List<Project>>

    @Insert
    suspend fun addProject(project: Project)

    @Query("SELECT * FROM conversations WHERE title LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun searchConversations(query: String): Flow<List<Conversation>>

    @Query("SELECT * FROM generation_jobs WHERE conversationId = :conversationId LIMIT 1")
    fun observeGenerationJob(conversationId: String): Flow<GenerationJob?>

    @Query("SELECT * FROM generation_jobs WHERE conversationId = :conversationId LIMIT 1")
    suspend fun getGenerationJob(conversationId: String): GenerationJob?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveGenerationJob(job: GenerationJob)
}

@Database(
    entities = [Conversation::class, ChatMessage::class, Project::class, GenerationJob::class],
    version = 2,
    exportSchema = true
)
abstract class OmniDatabase : RoomDatabase() {
    abstract fun dao(): OmniDao

    companion object {
        @Volatile
        private var instance: OmniDatabase? = null

        fun get(context: Context): OmniDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                OmniDatabase::class.java,
                "omniai.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `generation_jobs` (
                        `conversationId` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `error` TEXT,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`conversationId`)
                    )
                    """.trimIndent()
                )
            }
        }
    }
}
