package com.codevibe.smsgateway.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

object Status {
    const val QUEUED = "QUEUED"       // seen, not sent yet (cap reached or fetch failed)
    const val SENDING = "SENDING"
    const val SENT = "SENT"
    const val DELIVERED = "DELIVERED"
    const val FAILED = "FAILED"
    const val EXPIRED = "EXPIRED"

    /** Higher rank can replace lower rank; never the other way round. */
    fun rank(s: String) = when (s) {
        QUEUED -> 0
        SENDING -> 1
        SENT -> 2
        else -> 3 // DELIVERED, FAILED, EXPIRED
    }
}

/** One row per message id. Holds no OTP text and only the last 4 digits of the number. */
@Entity(tableName = "jobs")
data class JobEntity(
    @PrimaryKey val messageId: String,
    val last4: String,
    val status: String,
    val reason: String?,
    val createdAt: Long,
    val sentAt: Long?,
)

/** A result waiting to reach the server. */
@Entity(tableName = "pending_results")
data class PendingResult(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: String,
    val status: String,
    val reason: String?,
    val at: Long,
)

@Dao
interface JobDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(job: JobEntity): Long

    @Query("SELECT * FROM jobs WHERE messageId = :id")
    suspend fun get(id: String): JobEntity?

    @Query("UPDATE jobs SET status = :status, reason = :reason, sentAt = COALESCE(:sentAt, sentAt) WHERE messageId = :id")
    suspend fun update(id: String, status: String, reason: String?, sentAt: Long?)

    @Query("UPDATE jobs SET last4 = :last4 WHERE messageId = :id")
    suspend fun setLast4(id: String, last4: String)

    @Query("SELECT messageId FROM jobs WHERE status = 'QUEUED' ORDER BY createdAt")
    suspend fun queuedIds(): List<String>

    @Query("SELECT COUNT(*) FROM jobs WHERE sentAt IS NOT NULL AND sentAt >= :since")
    suspend fun countSentSince(since: Long): Int

    @Query("SELECT COUNT(*) FROM jobs WHERE sentAt IS NOT NULL AND sentAt >= :since")
    fun observeSentSince(since: Long): Flow<Int>

    @Query("SELECT * FROM jobs ORDER BY createdAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<JobEntity>>

    /** Keep only the newest 200 jobs. */
    @Query("DELETE FROM jobs WHERE messageId NOT IN (SELECT messageId FROM jobs ORDER BY createdAt DESC LIMIT 200)")
    suspend fun trim()

    @Query("DELETE FROM jobs")
    suspend fun clear()
}

@Dao
interface ResultDao {
    @Insert
    suspend fun insert(r: PendingResult): Long

    @Query("SELECT * FROM pending_results ORDER BY id")
    suspend fun all(): List<PendingResult>

    @Query("DELETE FROM pending_results WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM pending_results")
    suspend fun clear()
}

@Database(entities = [JobEntity::class, PendingResult::class], version = 1, exportSchema = false)
abstract class GatewayDb : RoomDatabase() {
    abstract fun jobs(): JobDao
    abstract fun results(): ResultDao
}
