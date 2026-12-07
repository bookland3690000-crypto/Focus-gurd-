package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FocusDatabase
import com.example.data.model.SessionType
import com.example.data.model.TimerStatus
import com.example.data.preferences.FocusPreferencesRepository
import com.example.data.repository.FocusRepository
import com.example.service.FocusTimerController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FocusTimerAndPersistenceTest {

    private lateinit var context: Context
    private lateinit var db: FocusDatabase
    private lateinit var prefs: FocusPreferencesRepository
    private lateinit var repository: FocusRepository
    private var fakeClockMs: Long = 1_700_000_000_000L
    private val createdControllers = mutableListOf<FocusTimerController>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FocusDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = FocusPreferencesRepository(context)
        runBlocking {
            prefs.saveTimerSnapshot(com.example.data.model.TimerSnapshot())
            prefs.updateSettings { com.example.data.model.FocusSettings() }
        }
        repository = FocusRepository(db, prefs)
    }

    @After
    fun teardown() {
        createdControllers.forEach { it.close() }
        createdControllers.clear()
        db.close()
    }

    private fun createController(): FocusTimerController {
        return FocusTimerController(
            context = context,
            repository = repository,
            timeProvider = { fakeClockMs },
            serviceStarter = { _, _ -> },
            alertNotifier = { _, _, _ -> },
            autoInit = false
        ).also { createdControllers += it }
    }

    @Test
    fun `start, pause, resume, background elapsed, and restart recovery work accurately`() = runBlocking {
        prefs.updateSettings { it.copy(focusMinutes = 25, shortBreakMinutes = 5, sessionsBeforeLongBreak = 2) }
        val controller = createController()
        controller.restoreFromStorage()

        // Start timer
        controller.startOrResumeSuspend()
        assertEquals(TimerStatus.RUNNING, controller.timerSnapshot.value.status)
        assertTrue(controller.isProtectionActive.value)
        assertEquals(1500, controller.timerSnapshot.value.remainingSeconds)

        // Simulate 10 seconds elapsed while backgrounded / screen locked
        fakeClockMs += 10_000L
        controller.tickOnceForTest()
        assertEquals(1490, controller.timerSnapshot.value.remainingSeconds)

        // Pause timer
        controller.pauseSuspend()
        assertEquals(TimerStatus.PAUSED, controller.timerSnapshot.value.status)
        assertEquals(1490, controller.timerSnapshot.value.remainingSeconds)

        // Resume timer and simulate app restart while running
        controller.startOrResumeSuspend()
        fakeClockMs += 5_000L

        val restartedController = createController()
        restartedController.restoreFromStorage()
        assertEquals(TimerStatus.RUNNING, restartedController.timerSnapshot.value.status)
        assertEquals(1485, restartedController.timerSnapshot.value.remainingSeconds)
    }

    @Test
    fun `completing focus transitions to short break then long break and records sessions`() = runBlocking {
        prefs.updateSettings { it.copy(focusMinutes = 1, shortBreakMinutes = 1, longBreakMinutes = 2, sessionsBeforeLongBreak = 2) }
        val controller = createController()
        controller.restoreFromStorage()

        // Session 1 -> Short Break
        controller.startOrResumeSuspend()
        fakeClockMs += 60_000L
        controller.tickOnceForTest()
        assertEquals(TimerStatus.COMPLETED, controller.timerSnapshot.value.status)
        assertEquals(SessionType.SHORT_BREAK, controller.timerSnapshot.value.sessionType)
        assertFalse(controller.isProtectionActive.value)

        // Complete Short Break -> back to Focus
        controller.startOrResumeSuspend()
        fakeClockMs += 60_000L
        controller.tickOnceForTest()
        assertEquals(SessionType.FOCUS, controller.timerSnapshot.value.sessionType)

        // Session 2 -> Long Break (since sessionsBeforeLongBreak == 2)
        controller.startOrResumeSuspend()
        fakeClockMs += 60_000L
        controller.tickOnceForTest()
        assertEquals(SessionType.LONG_BREAK, controller.timerSnapshot.value.sessionType)

        val recorded = repository.getAllSessionsOnce()
        assertEquals(3, recorded.size)
        assertTrue(recorded.all { it.completed })
    }

    @Test
    fun `stopping timer early records partial focus and deactivates protection`() = runBlocking {
        prefs.updateSettings { it.copy(focusMinutes = 25) }
        val controller = createController()
        controller.restoreFromStorage()

        controller.startOrResumeSuspend()
        assertTrue(controller.isProtectionActive.value)

        fakeClockMs += 30_000L
        controller.stopSuspend()

        assertEquals(TimerStatus.IDLE, controller.timerSnapshot.value.status)
        assertFalse(controller.isProtectionActive.value)
        val recorded = repository.getAllSessionsOnce()
        assertEquals(1, recorded.size)
        assertEquals(30, recorded.first().actualSeconds)
        assertFalse(recorded.first().completed)
    }

    @Test
    fun `website, youtube channel, and video rules persist in Room`() = runBlocking {
        repository.addWebsiteRule("https://www.tiktok.com/explore", isAllowed = false, includeSubdomains = true, note = "Short video")
        repository.addYouTubeChannel("https://www.youtube.com/@DistractChannel", "Distract Channel")
        repository.addYouTubeVideos("https://youtu.be/abc12345678\nhttps://www.youtube.com/watch?v=xyz98765432", "Blocked clip")

        val websites = repository.websiteRules.first()
        val channels = repository.youtubeChannelRules.first()
        val videos = repository.youtubeVideoRules.first()

        assertTrue(websites.any { it.pattern == "tiktok.com/explore" && !it.isAllowed })
        assertTrue(channels.any { it.channelIdentifier == "@distractchannel" })
        assertEquals(2, videos.size)

        // Delete website rule
        val addedSite = websites.first { it.pattern == "tiktok.com/explore" }
        repository.deleteWebsiteRule(addedSite)
        assertFalse(repository.websiteRules.first().any { it.pattern == "tiktok.com/explore" })
    }
}
