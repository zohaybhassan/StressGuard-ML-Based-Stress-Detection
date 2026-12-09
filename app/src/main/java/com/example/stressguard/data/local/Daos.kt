package com.example.stressguard.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Every DAO here exposes the same four shapes, because Phase 7's sync worker needs them all:
 * insert, read recent, read unsynced, mark synced. Plus a purge for the retention policy.
 */

@Dao
interface StressPredictionDao {

    @Insert
    suspend fun insert(prediction: StressPredictionEntity): Long

    /** Newest first. Backs the dashboard and, later, the trends screen. */
    @Query("SELECT * FROM stress_predictions ORDER BY recordedAtEpochMs DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<StressPredictionEntity>

    /** Live view for the dashboard, so a new prediction updates it without a manual refresh. */
    @Query("SELECT * FROM stress_predictions ORDER BY recordedAtEpochMs DESC LIMIT :limit")
    fun observeLatest(limit: Int): Flow<List<StressPredictionEntity>>

    @Query("SELECT * FROM stress_predictions WHERE recordedAtEpochMs >= :sinceEpochMs ORDER BY recordedAtEpochMs ASC")
    suspend fun since(sinceEpochMs: Long): List<StressPredictionEntity>

    /** Count of a given class since a timestamp — today's high-stress count, per plan §17. */
    @Query("SELECT COUNT(*) FROM stress_predictions WHERE classIndex = :classIndex AND recordedAtEpochMs >= :sinceEpochMs")
    suspend fun countOfClassSince(classIndex: Int, sinceEpochMs: Long): Int

    @Query("SELECT * FROM stress_predictions WHERE synced = 0 ORDER BY recordedAtEpochMs ASC LIMIT :limit")
    suspend fun unsynced(limit: Int = 500): List<StressPredictionEntity>

    @Query("UPDATE stress_predictions SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>)

    /**
     * Retention. Only removes rows already synced, so turning the network off for a month
     * cannot silently discard data that never reached the backend.
     */
    @Query("DELETE FROM stress_predictions WHERE recordedAtEpochMs < :cutoffEpochMs AND synced = 1")
    suspend fun deleteSyncedOlderThan(cutoffEpochMs: Long): Int

    @Query("SELECT COUNT(*) FROM stress_predictions WHERE synced = 0")
    suspend fun countUnsynced(): Int

    @Query("SELECT COUNT(*) FROM stress_predictions")
    suspend fun count(): Int

    @Query("SELECT recordedAtEpochMs FROM stress_predictions WHERE recordedAtEpochMs >= :sinceEpochMs")
    suspend fun timestampsSince(sinceEpochMs: Long): List<Long>

    /** Merges server history without replacing fresh offline rows from the live pipeline. */
    @Transaction
    suspend fun mergeRestored(rows: List<StressPredictionEntity>): Int {
        if (rows.isEmpty()) return 0
        val existing = timestampsSince(rows.minOf { it.recordedAtEpochMs }).toHashSet()
        val missing = rows
            .distinctBy { it.recordedAtEpochMs }
            .filterNot { it.recordedAtEpochMs in existing }
        missing.forEach { insert(it.copy(id = 0, synced = true)) }
        return missing.size
    }
}

@Dao
interface LatencyMetricDao {

    @Insert
    suspend fun insert(metric: LatencyMetricEntity): Long

    @Query("SELECT * FROM latency_metrics ORDER BY recordedAtEpochMs DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<LatencyMetricEntity>

    @Query("SELECT * FROM latency_metrics ORDER BY recordedAtEpochMs DESC LIMIT :limit")
    fun observeLatest(limit: Int): Flow<List<LatencyMetricEntity>>

    /**
     * Averages exclude cold starts, which include loading ~13.8 MB of ONNX and are not
     * representative of the steady-state path the latency claim is about.
     */
    @Query("SELECT AVG(receiveToPredictionMs) FROM latency_metrics WHERE coldStart = 0")
    suspend fun averageReceiveToPredictionMs(): Double?

    @Query("SELECT AVG(totalMs) FROM latency_metrics WHERE coldStart = 0")
    suspend fun averageTotalMs(): Double?

    @Query("SELECT AVG(predictionToAlertMs) FROM latency_metrics WHERE predictionToAlertMs IS NOT NULL")
    suspend fun averagePredictionToAlertMs(): Double?

    @Query("SELECT COUNT(*) FROM latency_metrics WHERE coldStart = 0")
    suspend fun steadyStateSampleCount(): Int

    @Query("SELECT * FROM latency_metrics WHERE synced = 0 ORDER BY recordedAtEpochMs ASC LIMIT :limit")
    suspend fun unsynced(limit: Int = 500): List<LatencyMetricEntity>

    @Query("UPDATE latency_metrics SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>)

    @Query("DELETE FROM latency_metrics WHERE recordedAtEpochMs < :cutoffEpochMs AND synced = 1")
    suspend fun deleteSyncedOlderThan(cutoffEpochMs: Long): Int

    @Query("SELECT COUNT(*) FROM latency_metrics WHERE synced = 0")
    suspend fun countUnsynced(): Int

    @Query("SELECT COUNT(*) FROM latency_metrics")
    suspend fun count(): Int
}

@Dao
interface DailyStepTotalDao {

    /**
     * Records a step count for a day, keeping whichever figure is higher.
     *
     * Highest rather than latest, because the watch's daily counter resets at midnight and a
     * reading that lands just after the reset would otherwise overwrite the whole day's total
     * with a number near zero — the exact failure this table exists to prevent.
     */
    @Query(
        """
        INSERT INTO daily_step_totals (date, steps, updatedAtEpochMs, source)
        VALUES (:date, :steps, :updatedAtEpochMs, 'watch')
        ON CONFLICT(date) DO UPDATE SET
            steps = CASE
                WHEN daily_step_totals.source = 'watch' THEN MAX(steps, excluded.steps)
                ELSE excluded.steps
            END,
            updatedAtEpochMs = excluded.updatedAtEpochMs,
            source = 'watch'
        """
    )
    suspend fun upsertWatchMax(date: String, steps: Int, updatedAtEpochMs: Long)

    /**
     * Stores Health Connect only as a fallback. Once the watch owns a day, a phone/Samsung
     * aggregate must not replace it because that aggregate can include steps from other devices.
     */
    @Query(
        """
        INSERT INTO daily_step_totals (date, steps, updatedAtEpochMs, source)
        VALUES (:date, :steps, :updatedAtEpochMs, 'health_connect')
        ON CONFLICT(date) DO UPDATE SET
            steps = MAX(steps, excluded.steps),
            updatedAtEpochMs = excluded.updatedAtEpochMs
        WHERE daily_step_totals.source = 'health_connect'
        """
    )
    suspend fun upsertHealthConnectFallback(date: String, steps: Int, updatedAtEpochMs: Long)

    @Query("SELECT steps FROM daily_step_totals WHERE date = :date")
    suspend fun totalFor(date: String): Int?

    @Query("SELECT * FROM daily_step_totals WHERE date = :date")
    suspend fun entryFor(date: String): DailyStepTotalEntity?

    /**
     * The most recent day before [beforeDate] that has a total, newest first.
     *
     * A gap is normal — the app is not worn every day — so this looks back rather than assuming
     * yesterday exists.
     */
    @Query("SELECT * FROM daily_step_totals WHERE date < :beforeDate ORDER BY date DESC LIMIT 1")
    suspend fun mostRecentBefore(beforeDate: String): DailyStepTotalEntity?

    @Query("SELECT * FROM daily_step_totals ORDER BY date DESC LIMIT :limit")
    suspend fun recent(limit: Int = 7): List<DailyStepTotalEntity>

    @Query("DELETE FROM daily_step_totals WHERE date < :cutoffDate")
    suspend fun deleteOlderThan(cutoffDate: String): Int

    @Query("SELECT COUNT(*) FROM daily_step_totals")
    suspend fun count(): Int
}

@Dao
interface WorkoutSessionDao {

    @Insert
    suspend fun insert(session: WorkoutSessionEntity): Long

    @Update
    suspend fun update(session: WorkoutSessionEntity)

    @Query(
        """
        SELECT * FROM workout_sessions
        WHERE status IN (:activeStatus, :pausedStatus)
        ORDER BY startedAtEpochMs DESC
        LIMIT 1
        """
    )
    suspend fun current(
        activeStatus: String = WorkoutSessionStatus.ACTIVE,
        pausedStatus: String = WorkoutSessionStatus.PAUSED,
    ): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun byId(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY startedAtEpochMs DESC LIMIT :limit")
    suspend fun latest(limit: Int = 10): List<WorkoutSessionEntity>

    @Query(
        """
        SELECT * FROM workout_sessions
        WHERE synced = 0 AND status = :completedStatus
        ORDER BY startedAtEpochMs
        LIMIT :limit
        """
    )
    suspend fun unsyncedCompleted(
        limit: Int = 500,
        completedStatus: String = WorkoutSessionStatus.COMPLETED,
    ): List<WorkoutSessionEntity>

    @Query("UPDATE workout_sessions SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE synced = 0 AND status = :completedStatus")
    suspend fun countUnsyncedCompleted(completedStatus: String = WorkoutSessionStatus.COMPLETED): Int

    @Query("SELECT COUNT(*) FROM workout_sessions")
    suspend fun count(): Int
}

object WorkoutSessionStatus {
    const val ACTIVE = "active"
    const val PAUSED = "paused"
    const val COMPLETED = "completed"
}

@Dao
interface HealthChecklistDao {

    /**
     * Saves the answers, replacing whatever was there.
     *
     * REPLACE rather than an insert-or-update pair because the row is a singleton: editing the
     * checklist is always a whole-form save, and there is no partial update to merge.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(checklist: HealthChecklistEntity)

    @Query("SELECT * FROM health_checklists WHERE id = :id")
    suspend fun current(id: Int = HealthChecklistEntity.SINGLETON_ID): HealthChecklistEntity?

    /** Live view, so the recommendation card updates when the user edits their answers. */
    @Query("SELECT * FROM health_checklists WHERE id = :id")
    fun observeCurrent(id: Int = HealthChecklistEntity.SINGLETON_ID): Flow<HealthChecklistEntity?>

    @Query("SELECT * FROM health_checklists WHERE synced = 0")
    suspend fun unsynced(): List<HealthChecklistEntity>

    @Query("UPDATE health_checklists SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Int>)

    @Query("SELECT COUNT(*) FROM health_checklists WHERE synced = 0")
    suspend fun countUnsynced(): Int

    /**
     * Clears the checklist on sign-out or account switch.
     *
     * Necessary rather than tidy: the table is keyed by a constant, not by user, so leaving a row
     * behind would attribute one person's medical answers to the next person who signs in on this
     * device — and the risk score would use them without any way to notice.
     */
    @Query("DELETE FROM health_checklists")
    suspend fun clear()
}

@Dao
interface AlertEventDao {

    @Insert
    suspend fun insert(alert: AlertEventEntity): Long

    /** Drives the cooldown, so it must survive a process restart. */
    @Query("SELECT * FROM alert_events ORDER BY firedAtEpochMs DESC LIMIT 1")
    suspend fun mostRecent(): AlertEventEntity?

    @Query("SELECT * FROM alert_events ORDER BY firedAtEpochMs DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<AlertEventEntity>

    @Query("SELECT * FROM alert_events ORDER BY firedAtEpochMs DESC LIMIT 1")
    fun observeMostRecent(): Flow<AlertEventEntity?>

    @Query("SELECT COUNT(*) FROM alert_events WHERE firedAtEpochMs >= :sinceEpochMs")
    suspend fun countSince(sinceEpochMs: Long): Int

    @Query("UPDATE alert_events SET dismissed = 1, synced = 0 WHERE id = :id AND dismissed = 0")
    suspend fun markDismissed(id: Long)

    @Query("SELECT * FROM alert_events WHERE synced = 0 ORDER BY firedAtEpochMs ASC LIMIT :limit")
    suspend fun unsynced(limit: Int = 500): List<AlertEventEntity>

    @Query("UPDATE alert_events SET synced = 1 WHERE id IN (:ids) AND dismissed = :dismissed")
    suspend fun markSynced(ids: List<Long>, dismissed: Boolean)

    @Query("DELETE FROM alert_events WHERE firedAtEpochMs < :cutoffEpochMs AND synced = 1")
    suspend fun deleteSyncedOlderThan(cutoffEpochMs: Long): Int

    @Query("SELECT COUNT(*) FROM alert_events WHERE synced = 0")
    suspend fun countUnsynced(): Int

    @Query("SELECT COUNT(*) FROM alert_events")
    suspend fun count(): Int
}

@Dao
interface StressFeedbackDao {

    @Insert
    suspend fun insert(feedback: StressFeedbackEntity): Long

    @Query("SELECT * FROM stress_feedback WHERE id = :id")
    suspend fun byId(id: Long): StressFeedbackEntity?

    @Query("SELECT * FROM stress_feedback WHERE respondedAtEpochMs IS NULL ORDER BY alertFiredAtEpochMs DESC LIMIT 1")
    suspend fun latestPending(): StressFeedbackEntity?

    @Query(
        """
        UPDATE stress_feedback SET
            confirmedStressed = :confirmedStressed,
            severity = :severity,
            respondedAtEpochMs = :respondedAtEpochMs,
            synced = 0
        WHERE id = :id
        """
    )
    suspend fun recordResponse(
        id: Long,
        confirmedStressed: Boolean,
        severity: Int?,
        respondedAtEpochMs: Long,
    ): Int

    /** Pending prompts stay local; only actual human labels are useful to the training store. */
    @Query("SELECT * FROM stress_feedback WHERE respondedAtEpochMs IS NOT NULL AND synced = 0 ORDER BY respondedAtEpochMs ASC LIMIT :limit")
    suspend fun unsyncedCompleted(limit: Int = 500): List<StressFeedbackEntity>

    @Query("UPDATE stress_feedback SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM stress_feedback WHERE respondedAtEpochMs IS NOT NULL AND synced = 0")
    suspend fun countUnsyncedCompleted(): Int

    @Query("DELETE FROM stress_feedback WHERE respondedAtEpochMs < :cutoffEpochMs AND synced = 1")
    suspend fun deleteSyncedOlderThan(cutoffEpochMs: Long): Int
}
