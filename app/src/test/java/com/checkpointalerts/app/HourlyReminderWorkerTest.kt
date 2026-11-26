package com.checkpointalerts.app

import com.checkpointalerts.app.data.Checkpoint
import com.checkpointalerts.app.data.CheckpointType
import com.checkpointalerts.app.work.HourlyReminderWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The hourly reminder fires only when every gate holds: the master
 * notifications switch is on, the hourly toggle is on, the hour is
 * 7 AM–10 PM, and at least one checkpoint dated today is in scope.
 * It reads only the local cache and never fetches.
 */
class HourlyReminderWorkerTest {

    private fun checkpoint(id: String, date: LocalDate, county: String = "Sevier") =
        Checkpoint(
            id = id,
            stateCode = "TN",
            county = county,
            city = "",
            location = "Some Road",
            date = date,
            type = CheckpointType.SOBRIETY,
            sourceUrl = ""
        )

    private val today = LocalDate.of(2026, 11, 20)

    private fun select(
        checkpoints: List<Checkpoint>,
        hour: Int = 12,
        notificationsEnabled: Boolean = true,
        hourlyRemindersEnabled: Boolean = true,
        inScope: (Checkpoint) -> Boolean = { true }
    ) = HourlyReminderWorker.selectTodays(
        checkpoints, today, hour,
        notificationsEnabled, hourlyRemindersEnabled, inScope
    )

    @Test
    fun notifiesForTodayCheckpointInScopeDuringHours() {
        val result = select(listOf(checkpoint("today", today)))
        assertEquals(listOf("today"), result.map { it.id })
    }

    @Test
    fun noNotificationWhenHourlyToggleOff() {
        val result = select(
            listOf(checkpoint("today", today)),
            hourlyRemindersEnabled = false
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun noNotificationWhenMasterNotificationsOff() {
        val result = select(
            listOf(checkpoint("today", today)),
            notificationsEnabled = false
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun noNotificationWhenNoCheckpointsToday() {
        val result = select(
            listOf(
                checkpoint("yesterday", today.minusDays(1)),
                checkpoint("tomorrow", today.plusDays(1))
            )
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun noNotificationBefore7am() {
        val result = select(listOf(checkpoint("today", today)), hour = 6)
        assertTrue(result.isEmpty())
    }

    @Test
    fun noNotificationAfter10pm() {
        val result = select(listOf(checkpoint("today", today)), hour = 23)
        assertTrue(result.isEmpty())
    }

    @Test
    fun notifiesAt7amAnd10pmBoundaries() {
        val list = listOf(checkpoint("today", today))
        assertEquals(listOf("today"), select(list, hour = 7).map { it.id })
        assertEquals(listOf("today"), select(list, hour = 22).map { it.id })
    }

    @Test
    fun noNotificationForOutOfScopeCheckpoint() {
        val result = select(
            listOf(checkpoint("today-far", today, county = "Davidson")),
            inScope = { it.county == "Sevier" }
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun onlyTodaysCheckpointsAreReturned() {
        val list = listOf(
            checkpoint("today", today),
            checkpoint("tomorrow", today.plusDays(1)),
            checkpoint("yesterday", today.minusDays(1))
        )
        assertEquals(listOf("today"), select(list).map { it.id })
    }
}
