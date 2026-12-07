package com.vinyllocal.app.data.db

import android.content.Context
import androidx.room.*
import com.vinyllocal.app.data.Song

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val track: Int,
    val durationMs: Long,
    val uri: String,
)

fun SongEntity.toSong() = Song(id, title, artist, album, albumId, track, durationMs, uri)
fun Song.toEntity() = SongEntity(id, title, artist, album, albumId, track, durationMs, uriString)

@Dao
abstract class SongDao {
    @Query("SELECT * FROM songs")
    abstract suspend fun all(): List<SongEntity>

    @Query("DELETE FROM songs")
    abstract suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(list: List<SongEntity>)

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    abstract suspend fun deleteIds(ids: List<Long>)

    /** Escritura incremental: solo inserta/actualiza lo nuevo y borra lo que ya no existe. */
    @Transaction
    open suspend fun applyDiff(upserts: List<SongEntity>, removed: List<Long>) {
        removed.chunked(500).forEach { deleteIds(it) }
        upserts.chunked(500).forEach { insert(it) }
    }

    @Transaction
    open suspend fun replaceAll(list: List<SongEntity>) {
        clear()
        insert(list)
    }
}

@Database(entities = [SongEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "vinyl.db"
            ).build().also { instance = it }
        }
    }
}
