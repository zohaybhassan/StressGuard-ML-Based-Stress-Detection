package com.example.stressguard.data

import android.content.Context
import android.util.Log
import com.example.stressguard.SessionManager
import com.example.stressguard.data.local.StressGuardDatabase
import com.example.stressguard.data.sync.SyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Everything on this device that belongs to the signed-in user, and how to remove it.
 *
 * Needed because none of the local storage is keyed by user. The Room tables, the profile in
 * SharedPreferences and the sleep cache all describe "the person using this phone", which was true
 * while there was no way to sign out. Adding one makes it false, and the consequences are not
 * cosmetic:
 *
 *  - `SupabaseSyncWorker` attaches `AuthRepository.currentUser.id` to whatever is queued **at
 *    upload time**. A previous user's unsynced predictions would therefore be uploaded into the
 *    next user's account, under their `user_id`, passing RLS because the client genuinely is
 *    authenticated as them.
 *  - The health checklist is a list of medical conditions. Leaving it behind would attribute one
 *    person's answers to another, and the risk score would use them with no way to notice.
 *  - `StepHistory` and `SleepCache` feed the model directly, so a stale one silently predicts from
 *    someone else's body.
 *
 * Signing out is an explicit act, so discarding unsynced rows is the right trade — but the count is
 * exposed by [pendingUploadCount] so the user can be told before it happens rather than after.
 */
object LocalUserData {

    private const val TAG = "AUTH"
    private val accountMutex = Mutex()

    /** Prevent queue uploads from racing a wipe or ownership change. */
    suspend fun <T> withAccountLock(action: suspend () -> T): T = accountMutex.withLock { action() }

    /** No new owner is recorded until every previous-user store has been cleared. */
    suspend fun prepareForUser(context: Context, userId: String): Boolean = withContext(Dispatchers.IO) {
        accountMutex.withLock {
            try {
                val previous = SessionManager.getLastUserId(context)
                if (previous != null && previous != userId && !clearLocked(context)) return@withLock false
                SessionManager.setLastUserId(context, userId)
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { false }
        }
    }

    /**
     * How many locally stored rows have not reached Supabase yet.
     *
     * Worth asking before signing out: these are lost, and a user who has been offline for a week
     * deserves to know that before they tap rather than to discover it afterwards.
     */
    suspend fun pendingUploadCount(context: Context): Int = runCatching {
        val database = StressGuardDatabase.get(context)
        database.stressPredictions().countUnsynced() +
            database.latencyMetrics().countUnsynced() +
            database.alertEvents().countUnsynced() +
            database.healthChecklists().countUnsynced() +
            database.stressFeedback().countUnsyncedCompleted()
    }.getOrDefault(0)

    /**
     * Wipes local user data before sign-out. Failure preserves ownership and blocks the transition.
     *
     * The ownership/profile marker is cleared last, after durable and in-memory health state.
     */
    suspend fun clear(context: Context): Boolean = withContext(Dispatchers.IO) {
        accountMutex.withLock { clearLocked(context) }
    }

    private suspend fun clearLocked(context: Context): Boolean = try {
        val database = StressGuardDatabase.get(context)
        StressPipeline.get(context).clearLocalUser {
            database.clearAllTables()
            SleepCache(context).clear()
            SyncState(context).clear()
            SessionManager.clear(context)
        }
        Log.i(TAG, "local user data cleared")
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Log.e(TAG, "Local cleanup failed; account transition blocked")
        false
    }
}
