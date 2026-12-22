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
}

@Database(
    entities = [Conversation::class, ChatMessage::class, Project::class],
    version = 1,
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
            ).build().also { instance = it }
        }
    }
}
