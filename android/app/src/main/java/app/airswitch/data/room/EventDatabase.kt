package app.airswitch.data.room

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val atMs: Long,
    val category: String,
    val message: String,
)

@Dao
interface EventDao {
    @Insert
    suspend fun insert(event: EventEntity)

    @Query("SELECT * FROM events ORDER BY atMs DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<EventEntity>>

    @Query("DELETE FROM events WHERE id NOT IN (SELECT id FROM events ORDER BY atMs DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("DELETE FROM events")
    suspend fun clear()
}

@Database(entities = [EventEntity::class], version = 1, exportSchema = false)
abstract class AirSwitchDatabase : RoomDatabase() {
    abstract fun events(): EventDao
}
