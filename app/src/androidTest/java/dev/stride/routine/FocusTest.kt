package dev.stride.routine

import android.app.NotificationManager
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.service.notification.ZenPolicy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusTest {
    private val app = ApplicationProvider.getApplicationContext<Stride>()
    private val sample = Session(subject = 8, name = "Geography", topic = "Rivers",
        target = 60000L, anchor = 1000L, boot = 9)

    @Test fun excludesBreaksAndCapsElapsed() {
        val paused = sample.checkpoint(12500, 9).copy(paused = true)
        assertEquals(11500L, paused.spent(65000))
        val resumed = paused.checkpoint(65000, 9).copy(paused = false)
        assertEquals(16500L, resumed.spent(70000))
        val ended = resumed.checkpoint(200000, 9)
        assertTrue(ended.finished)
        assertEquals(60000L, ended.elapsed)
        assertEquals("1:00:01", clockText(3601000))
    }

    @Test fun rebootKeepsOnlyCheckpoint() {
        val saved = sample.checkpoint(26000, 9)
        val recovered = saved.checkpoint(150000, 10)
        assertTrue(recovered.paused)
        assertEquals(25000L, recovered.spent(250000))
    }

    @Test fun savedTimeAndDiscard() = runBlocking {
        val store = Room.inMemoryDatabaseBuilder(app, Store::class.java).build()
        try {
            val db = store.journal()
            val id = db.begin(sample)
            assertEquals(0L, db.studied(sample.day).first())
            db.change(sample.copy(id = id, finished = true, elapsed = 22000))
            val second = db.begin(sample)
            db.discard(sample.copy(id = second))
            assertNull(db.currentSession())
            assertEquals("Rivers", db.history().first().single().topic)
            assertEquals(22000L, db.studied(sample.day).first())
            assertEquals(0L, db.studied(sample.day + 1).first())
        } finally { store.close() }
    }

    @Test fun isolatedNotificationActionsAndExpiry() = runBlocking {
        Assume.assumeTrue(app.packageName.endsWith(".plancheck"))
        val manager = app.getSystemService(NotificationManager::class.java)
        assertTrue(manager.areNotificationsEnabled())
        assertFalse(manager.isNotificationPolicyAccessGranted)
        suspend fun waitFor(condition: suspend () -> Boolean) {
            withTimeout(90000) { while (!condition()) delay(150) }
        }
        fun action(name: String) = manager.activeNotifications.flatMap {
            it.notification.actions?.toList().orEmpty()
        }.find { it.title.toString() == name }
        val db = app.db
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            db.seedPlan()
            val subject = db.plans().first().first { it.kind == STUDY }
            fun start(topic: String) {
                scenario.onActivity { it.timerCommand(Action.START, subject.id, topic, 1, quiet = true) }
            }
            start("Notification test")
            waitFor { action("Pause") != null && FocusRule.status.value.contains("unavailable") }
            delay(1400)
            action("Pause")!!.actionIntent.send()
            waitFor { db.currentSession()?.paused == true && action("Resume") != null }
            val paused = db.currentSession()!!.elapsed
            delay(1100)
            assertEquals(paused, db.currentSession()!!.elapsed)
            action("Resume")!!.actionIntent.send()
            waitFor { db.currentSession()?.paused == false && action("Pause") != null }
            delay(1200)
            action("Finish & save")!!.actionIntent.send()
            waitFor { db.currentSession() == null && !FocusService.alive }
            assertTrue(db.history().first().first().elapsed > paused)
            start("Discard test")
            waitFor { db.currentSession() != null }
            app.timerCommand(Action.DISCARD, db.currentSession()!!.id)
            waitFor { db.currentSession() == null && !FocusService.alive }
            assertFalse(db.history().first().any { it.topic == "Discard test" })
            start("Background countdown")
            waitFor { db.currentSession() != null }
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            waitFor { db.currentSession() == null && !FocusService.alive }
            val completed = db.history().first().first()
            assertEquals("Background countdown", completed.topic)
            assertEquals(60000L, completed.elapsed)
        } finally { scenario.close() }
    }

    @Test fun callsOnlyOnDisposableDevice() = runBlocking {
        Assume.assumeTrue(app.packageName.endsWith(".plancheck") &&
            InstrumentationRegistry.getArguments().getString("testRule") == "yes")
        val manager = app.getSystemService(NotificationManager::class.java)
        assertTrue(manager.isNotificationPolicyAccessGranted)
        val original = manager.currentInterruptionFilter
        val rule = FocusRule(app)
        try {
            rule.enable()
            delay(2500)
            val mine = manager.automaticZenRules.values.single { it.name == "Stride focus" }
            val policy = requireNotNull(mine.zenPolicy)
            assertEquals(ZenPolicy.PEOPLE_TYPE_ANYONE, policy.priorityCallSenders)
            assertEquals(ZenPolicy.STATE_DISALLOW, policy.priorityCategoryMessages)
            assertEquals(ZenPolicy.STATE_DISALLOW, policy.priorityCategoryAlarms)
            assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, manager.currentInterruptionFilter)
        } finally { rule.release() }
        delay(2000)
        assertTrue(manager.automaticZenRules.values.none { it.name == "Stride focus" })
        assertEquals(original, manager.currentInterruptionFilter)
    }
}
