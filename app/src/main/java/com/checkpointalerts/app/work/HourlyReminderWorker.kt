package com.checkpointalerts.app.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.CoroutineWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.checkpointalerts.app.data.Checkpoint
import com.checkpointalerts.app.data.CheckpointRepository
import com.checkpointalerts.app.data.SettingsStore
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Hourly reminder on checkpoint days. Once an hour, 7 AM–10 PM, on days
 * with a checkpoint in the user's area, posts a single digest
 * notification about today's checkpoints. Reads only the local cache —
 * it never fetches, so it never triggers a network refresh; the daily
 * [RefreshWorker] owns data fetching. This is separate from (and in
 * addition to) the once-per-day day-before/day-of notifications, which
 * are left exactly as they are.
 *
 * WorkManager periodic work is best-effort timing: the run lands about
 * once an hour, not on the hour, and battery optimization can delay it.
 */
class HourlyReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            doWorkInner()
        } catch (_: Throwable) {
            // A worker failure must never take the app process down.
            Result.failure()
        }
    }

    private fun doWorkInner(): Result {
        val context = applicationContext
        val settings = SettingsStore(context)
        val repo = CheckpointRepository(context, settings)
        // Cache only — no network call here.
        repo.loadCache()
        val todays = selectTodays(
            checkpoints = repo.state.value.checkpoints,
            today = LocalDate.now(),
            hour = LocalTime.now().hour,
            notificationsEnabled = settings.notificationsEnabled,
            hourlyRemindersEnabled = settings.hourlyRemindersEnabled,
            inScope = { repo.inScope(it) }
        )
        if (todays.isNotEmpty()) {
            NotificationHelper.notifyHourly(context, todays)
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_NAME = "hourly-reminder"

        /** First hour reminders may fire. */
        const val FIRST_HOUR = 7
        /** Last hour reminders may fire. */
        const val LAST_HOUR = 22

        /**
         * Which in-scope checkpoints dated [today] earn an hourly digest
         * right now: all gates must hold — the master notifications
         * switch is on, the hourly toggle is on, the current hour is
         * within 7 AM–10 PM, and at least one checkpoint dated today is
         * in the user's scope. Exposed for unit tests.
         */
        fun selectTodays(
            checkpoints: List<Checkpoint>,
            today: LocalDate,
            hour: Int,
            notificationsEnabled: Boolean,
            hourlyRemindersEnabled: Boolean,
            inScope: (Checkpoint) -> Boolean
        ): List<Checkpoint> {
            if (!notificationsEnabled) return emptyList()
            if (!hourlyRemindersEnabled) return emptyList()
            if (hour < FIRST_HOUR || hour > LAST_HOUR) return emptyList()
            return checkpoints.filter { it.date == today && inScope(it) }
        }

        /** Hourly digest. KEEP so re-enqueueing never duplicates the job. */
        fun enqueuePeriodic(context: Context) {
            val work = PeriodicWorkRequestBuilder<HourlyReminderWorker>(1, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, work
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
        }

        /** Make the scheduled work match the setting: scheduled when the
         *  hourly toggle is on, cancelled when it is off. Call at app
         *  start and after boot. */
        fun sync(context: Context) {
            if (SettingsStore(context).hourlyRemindersEnabled) {
                enqueuePeriodic(context)
            } else {
                cancel(context)
            }
        }
    }
}
