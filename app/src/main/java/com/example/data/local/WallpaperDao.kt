package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WallpaperDao {
    @Query("SELECT * FROM wallpapers ORDER BY lastUsedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<WallpaperEntity>>

    @Query("SELECT * FROM wallpapers WHERE isFavorite = 1 ORDER BY lastUsedAt DESC")
    fun observeFavorites(): Flow<List<WallpaperEntity>>

    @Query("SELECT * FROM wallpapers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): WallpaperEntity?

    @Query("SELECT * FROM wallpapers ORDER BY lastUsedAt DESC")
    suspend fun getAllOnce(): List<WallpaperEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: WallpaperEntity): Long

    @Update
    suspend fun update(entity: WallpaperEntity)

    @Query("UPDATE wallpapers SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE wallpapers SET title = :title, category = :category WHERE id = :id")
    suspend fun updateDetails(id: Long, title: String, category: String)

    @Query("DELETE FROM wallpapers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM wallpapers WHERE isFavorite = 0")
    suspend fun deleteNonFavorites()

    @Query("DELETE FROM wallpapers")
    suspend fun deleteAll()
}
