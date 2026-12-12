package com.qingyi5427.ngaqing.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.ColumnInfo
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorites", primaryKeys = ["ownerUid", "tid"])
data class FavoriteEntity(
    val tid: String,
    val title: String,
    val fid: String,
    val author: String,
    val folder: String = "默认",
    val ts: Long = System.currentTimeMillis(),
    val ownerUid: String = "",
    @ColumnInfo(defaultValue = "'local'") val source: String = "local"
)

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites WHERE ownerUid = :ownerUid ORDER BY ts DESC")
    fun all(ownerUid: String): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE ownerUid = :ownerUid AND tid = :tid LIMIT 1")
    suspend fun get(ownerUid: String, tid: String): FavoriteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(f: FavoriteEntity)

    @Delete
    suspend fun delete(f: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE ownerUid = :ownerUid AND tid = :tid")
    suspend fun deleteByTid(ownerUid: String, tid: String)

    @Query("DELETE FROM favorites WHERE ownerUid = :ownerUid AND tid = :tid AND source = 'server'")
    suspend fun deleteServerCache(ownerUid: String, tid: String)

    @Query("UPDATE favorites SET folder = :folder WHERE ownerUid = :ownerUid AND tid = :tid")
    suspend fun updateFolder(ownerUid: String, tid: String, folder: String)
}

@Entity(tableName = "server_favorite_folders", primaryKeys = ["ownerUid", "folderId"])
data class ServerFavoriteFolderEntity(
    val ownerUid: String,
    val folderId: String,
    val name: String,
    val count: Int,
    val isDefault: Boolean
)

@Entity(tableName = "server_favorite_memberships", primaryKeys = ["ownerUid", "tid", "folderId"])
data class ServerFavoriteMembershipEntity(
    val ownerUid: String,
    val tid: String,
    val folderId: String
)

@Dao
interface ServerFavoriteDao {
    @Query("SELECT * FROM server_favorite_folders WHERE ownerUid = :ownerUid ORDER BY isDefault DESC, folderId")
    suspend fun folders(ownerUid: String): List<ServerFavoriteFolderEntity>

    @Query("SELECT * FROM server_favorite_memberships WHERE ownerUid = :ownerUid AND tid = :tid")
    suspend fun memberships(ownerUid: String, tid: String): List<ServerFavoriteMembershipEntity>

    @Query("SELECT * FROM server_favorite_memberships WHERE ownerUid = :ownerUid")
    suspend fun allMemberships(ownerUid: String): List<ServerFavoriteMembershipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putFolder(folder: ServerFavoriteFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMembership(membership: ServerFavoriteMembershipEntity)

    @Query("DELETE FROM server_favorite_folders WHERE ownerUid = :ownerUid")
    suspend fun clearFolders(ownerUid: String)

    @Query("DELETE FROM server_favorite_memberships WHERE ownerUid = :ownerUid")
    suspend fun clearMemberships(ownerUid: String)

    @Query("DELETE FROM server_favorite_memberships WHERE ownerUid = :ownerUid AND tid = :tid AND folderId = :folderId")
    suspend fun deleteMembership(ownerUid: String, tid: String, folderId: String)

    @Query("DELETE FROM server_favorite_memberships WHERE ownerUid = :ownerUid AND tid = :tid")
    suspend fun clearMembershipsForTid(ownerUid: String, tid: String)
}

@Entity(tableName = "history", primaryKeys = ["ownerUid", "tid"])
data class HistoryEntity(
    val tid: String,
    val title: String,
    val author: String,
    val fid: String,
    val lastVisited: Long = System.currentTimeMillis(),
    val lastFloor: Int = 0,
    val ownerUid: String = ""
)

@Dao
interface HistoryDao {
    @Query("SELECT COUNT(*) FROM history WHERE ownerUid = :owner")
    suspend fun count(owner: String): Int

    @Query("SELECT * FROM history WHERE ownerUid = :ownerUid ORDER BY lastVisited DESC")
    fun all(ownerUid: String): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE ownerUid = :ownerUid ORDER BY lastVisited DESC LIMIT 1")
    fun latest(ownerUid: String): Flow<List<HistoryEntity>>

    @Query("SELECT tid FROM history WHERE ownerUid = :ownerUid")
    fun visitedTids(ownerUid: String): Flow<List<String>>

    @Query("SELECT * FROM history WHERE ownerUid = :ownerUid AND tid = :tid LIMIT 1")
    suspend fun get(ownerUid: String, tid: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HistoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(item: HistoryEntity)

    @Query("""UPDATE history SET
        title = CASE WHEN :title != '' THEN :title ELSE title END,
        author = CASE WHEN :author != '' THEN :author ELSE author END,
        fid = CASE WHEN :fid != '' THEN :fid ELSE fid END,
        lastVisited = :visited
        WHERE ownerUid = :ownerUid AND tid = :tid""")
    suspend fun updateMetadata(ownerUid: String, tid: String, title: String,
                               author: String, fid: String, visited: Long)

    @Query("UPDATE history SET lastFloor = :floor WHERE ownerUid = :ownerUid AND tid = :tid AND lastFloor != :floor")
    suspend fun updateFloor(ownerUid: String, tid: String, floor: Int)

    @Query("DELETE FROM history WHERE ownerUid = :ownerUid AND tid = :tid")
    suspend fun deleteByTid(ownerUid: String, tid: String)

    @Query("DELETE FROM history WHERE ownerUid = :ownerUid")
    suspend fun clear(ownerUid: String)
}

@Entity(tableName = "favorite_boards", primaryKeys = ["ownerUid", "key"])
data class FavoriteBoardEntity(
    val key: String,
    val fid: String,
    val stid: String,
    val name: String,
    val info: String,
    val addedAt: Long = System.currentTimeMillis(),
    val ownerUid: String = ""
)

@Entity(tableName = "response_cache", primaryKeys = ["ownerUid", "key"])
data class ResponseCacheEntity(
    val key: String,
    val payload: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val ownerUid: String = ""
)

data class CacheUsage(val total: Long, val posts: Long, val notifications: Long, val bytes: Long)

@Dao
interface ResponseCacheDao {
    @Query("SELECT COUNT(*) FROM response_cache WHERE ownerUid = :owner AND `key` LIKE :pattern")
    suspend fun count(owner: String, pattern: String): Int

    @Query("""SELECT COUNT(*) AS total,
        COUNT(CASE WHEN `key` LIKE 'posts:%' THEN 1 END) AS posts,
        COUNT(CASE WHEN `key` LIKE 'notification:%' THEN 1 END) AS notifications,
        COALESCE(SUM(length(CAST(payload AS BLOB))), 0) AS bytes
        FROM response_cache WHERE ownerUid = :owner""")
    suspend fun usage(owner: String): CacheUsage

    @Query("DELETE FROM response_cache WHERE ownerUid = :owner AND `key` LIKE :pattern")
    suspend fun clearGroup(owner: String, pattern: String)

    @Query("DELETE FROM response_cache WHERE ownerUid = :owner AND `key` NOT LIKE 'posts:%' AND `key` NOT LIKE 'notification:%'")
    suspend fun clearTransient(owner: String)

    @Query("SELECT * FROM response_cache WHERE ownerUid = :owner AND `key` LIKE 'notification:%'")
    suspend fun notifications(owner: String): List<ResponseCacheEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(items: List<ResponseCacheEntity>)

    @Query("SELECT * FROM response_cache WHERE ownerUid = :ownerUid AND `key` = :key LIMIT 1")
    suspend fun get(ownerUid: String, key: String): ResponseCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: ResponseCacheEntity)

    @Query("DELETE FROM response_cache WHERE ownerUid = :ownerUid")
    suspend fun clear(ownerUid: String)

    @Query("DELETE FROM response_cache WHERE `key` NOT LIKE 'posts:%' AND `key` NOT LIKE 'notification:%' AND updatedAt < :before")
    suspend fun pruneTransient(before: Long)
}

@Entity(tableName = "drafts", primaryKeys = ["ownerUid", "key"])
data class DraftEntity(
    val key: String,
    val kind: String,
    val tid: String = "",
    val fid: String = "",
    val stid: String = "",
    val targetPid: String = "",
    val targetAuthor: String = "",
    val targetFloor: Int = 0,
    val subject: String = "",
    val content: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val ownerUid: String = ""
)

@Dao
interface DraftDao {
    @Query("SELECT EXISTS(SELECT 1 FROM drafts WHERE ownerUid = :ownerUid)")
    fun hasDrafts(ownerUid: String): Flow<Boolean>

    @Query("SELECT * FROM drafts WHERE ownerUid = :ownerUid AND `key` = :key LIMIT 1")
    suspend fun get(ownerUid: String, key: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE ownerUid = :ownerUid ORDER BY updatedAt DESC")
    fun all(ownerUid: String): Flow<List<DraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: DraftEntity)

    @Query("DELETE FROM drafts WHERE ownerUid = :ownerUid AND `key` = :key")
    suspend fun delete(ownerUid: String, key: String)
}

@Entity(tableName = "watched_threads", primaryKeys = ["ownerUid", "tid"])
data class WatchedThreadEntity(
    val tid: String,
    val title: String,
    val fid: String,
    val lastKnownReplies: Int = 0,
    val lastSeenReplies: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val ownerUid: String = ""
)

@Dao
interface WatchedThreadDao {
    @Query("SELECT * FROM watched_threads WHERE ownerUid = :ownerUid ORDER BY updatedAt DESC")
    fun all(ownerUid: String): Flow<List<WatchedThreadEntity>>

    @Query("SELECT * FROM watched_threads WHERE ownerUid = :ownerUid AND tid = :tid LIMIT 1")
    suspend fun get(ownerUid: String, tid: String): WatchedThreadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: WatchedThreadEntity)

    @Query("DELETE FROM watched_threads WHERE ownerUid = :ownerUid AND tid = :tid")
    suspend fun delete(ownerUid: String, tid: String)
}

@Dao
interface FavoriteBoardDao {
    @Query("SELECT * FROM favorite_boards WHERE ownerUid = :ownerUid ORDER BY addedAt DESC")
    fun all(ownerUid: String): Flow<List<FavoriteBoardEntity>>

    @Query("SELECT * FROM favorite_boards WHERE ownerUid = :ownerUid AND `key` = :key LIMIT 1")
    suspend fun get(ownerUid: String, key: String): FavoriteBoardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: FavoriteBoardEntity)

    @Query("UPDATE favorite_boards SET addedAt = :orderValue WHERE ownerUid = :ownerUid AND `key` = :key")
    suspend fun updateOrder(ownerUid: String, key: String, orderValue: Long)

    @Query("DELETE FROM favorite_boards WHERE ownerUid = :ownerUid AND `key` = :key")
    suspend fun deleteByKey(ownerUid: String, key: String)
}

@Database(
    entities = [
        FavoriteEntity::class,
        HistoryEntity::class,
        FavoriteBoardEntity::class,
        ResponseCacheEntity::class,
        DraftEntity::class,
        WatchedThreadEntity::class,
        ServerFavoriteFolderEntity::class,
        ServerFavoriteMembershipEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun serverFavoriteDao(): ServerFavoriteDao
    abstract fun historyDao(): HistoryDao
    abstract fun favoriteBoardDao(): FavoriteBoardDao
    abstract fun responseCacheDao(): ResponseCacheDao
    abstract fun draftDao(): DraftDao
    abstract fun watchedThreadDao(): WatchedThreadDao

    companion object {
        const val NAME = "nga_client.db"
    }
}
