package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.prem.tejas.data.local.entity.CalendarEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarEventDao {

    @Query(
        """
        SELECT * FROM calendar_events
        WHERE end_time_millis >= :rangeStartMillis
          AND start_time_millis <= :rangeEndMillis
        ORDER BY is_all_day DESC, start_time_millis ASC, id ASC
        """
    )
    fun observeEventsInRange(
        rangeStartMillis: Long,
        rangeEndMillis: Long
    ): Flow<List<CalendarEventEntity>>

    @Query(
        """
        SELECT * FROM calendar_events
        WHERE end_time_millis >= :dayStartMillis
          AND start_time_millis <= :dayEndMillis
        ORDER BY is_all_day DESC, start_time_millis ASC, id ASC
        """
    )
    fun observeEventsForDate(
        dayStartMillis: Long,
        dayEndMillis: Long
    ): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CalendarEventEntity?>

    @Query("SELECT * FROM calendar_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CalendarEventEntity?

    @Query(
        """
        SELECT * FROM calendar_events
        WHERE reminder_enabled = 1
          AND start_time_millis >= :nowMillis
        ORDER BY start_time_millis ASC, id ASC
        """
    )
    suspend fun getUpcomingNotificationEvents(nowMillis: Long): List<CalendarEventEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: CalendarEventEntity): Long

    @Update
    suspend fun update(event: CalendarEventEntity)

    @Delete
    suspend fun delete(event: CalendarEventEntity)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteById(id: Long)
}

