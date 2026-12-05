package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoRecordDao {
    @Query("SELECT * FROM photo_records ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<PhotoRecordEntity>>

    @Query("SELECT * FROM photo_records WHERE uriString = :uri LIMIT 1")
    suspend fun getByUri(uri: String): PhotoRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PhotoRecordEntity): Long

    @Update
    suspend fun update(entity: PhotoRecordEntity)

    @Query("UPDATE photo_records SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE photo_records SET isTrashed = :trashed WHERE id = :id")
    suspend fun setTrashed(id: Long, trashed: Boolean)

    @Query("UPDATE photo_records SET albumName = :albumName WHERE id = :id")
    suspend fun moveToAlbum(id: Long, albumName: String)

    @Query("DELETE FROM photo_records WHERE id = :id")
    suspend fun deleteForever(id: Long)
}

@Dao
interface AlbumDao {
    @Query("SELECT * FROM albums ORDER BY createdAtMillis DESC")
    fun observeAlbums(): Flow<List<AlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(album: AlbumEntity): Long

    @Query("DELETE FROM albums WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface EditHistoryDao {
    @Query("SELECT * FROM edit_history WHERE targetUriString = :uri ORDER BY updatedAtMillis DESC LIMIT 1")
    suspend fun getLatestForUri(uri: String): EditHistoryEntity?

    @Query("SELECT * FROM edit_history ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<EditHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: EditHistoryEntity): Long
}

@Dao
interface AiHistoryDao {
    @Query("SELECT * FROM ai_history ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeAll(): Flow<List<AiHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AiHistoryEntity): Long

    @Query("DELETE FROM ai_history")
    suspend fun clearAll()
}

@Dao
interface CameraProfileDao {
    @Query("SELECT * FROM camera_profiles ORDER BY id ASC")
    fun observeProfiles(): Flow<List<CameraProfileEntity>>

    @Query("SELECT COUNT(*) FROM camera_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: CameraProfileEntity): Long

    @Query("DELETE FROM camera_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CustomFilterDao {
    @Query("SELECT * FROM custom_filters ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<CustomFilterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(filter: CustomFilterEntity)

    @Query("UPDATE custom_filters SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM custom_filters WHERE id = :id")
    suspend fun deleteById(id: String)
}
