package com.expnso.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.expnso.app.capture.CategoryActionReceiver
import com.expnso.app.data.Backup
import com.expnso.app.data.Message
import com.expnso.app.data.Payment
import com.expnso.core.SourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSettings

/** Message in, notification out, against the real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaymentFlowTest {
    private val app: ExpnsoApp = ApplicationProvider.getApplicationContext()
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java))

    @Before fun allowNotifications() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun sms(rupees: Int, to: String, ref: String) = Message(
        "Sent Rs.$rupees.00\nFrom HDFC Bank A/C *1234\nTo $to\nOn 24/12/26\nRef $ref\nNot You?", SourceKind.SMS, "sms", System.currentTimeMillis(),
    )

    private fun gpay(rupees: Int, to: String) =
        Message("Payment successful You paid ₹$rupees to $to", SourceKind.PAYMENT_APP, "gpay", System.currentTimeMillis())

    /** The card loads on the main thread, so the test must not block it. */
    private fun withMainThreadFree(test: suspend () -> Unit) {
        ShadowChoreographer.setPaused(true) // or the card's endless animation keeps the main thread busy
        val job = CoroutineScope(Dispatchers.Default).async { test() }
        val end = System.currentTimeMillis() + 30_000
        while (job.isActive && System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
        assertTrue("timed out", job.isCompleted)
        runBlocking { job.await() }
    }

    private suspend fun payments() = app.repository.payments.first()
    private suspend fun food() = app.repository.categories.first().first { it.key == "food" }
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun titles(tag: String) = notifications.allNotifications.filter { it.channelId == tag }.map { it.title() }

    @Test fun `a bank SMS asks for a category with the front ones as buttons`() = runBlocking {
        app.tracker.onMessage(sms(250, "SWIGGY", "635812345678"))
        val note = notifications.allNotifications.single()
        assertEquals("₹250 to Swiggy", note.title())
        assertEquals(listOf("🍔 Food", "🚕 Transport", "🛍️ Shopping"), note.actions.map { it.title.toString() })
    }

    @Test fun `front categories follow the user's choice and make room for a likely one`() = runBlocking {
        app.repository.seed()
        val byKey = app.repository.categories.first().associateBy { it.key }
        app.settings.setFrontCategories(listOf("bills", "food", "rent", "fun").map { byKey[it]!!.id })
        fun payment(name: String) = Payment(amountPaise = 100, merchant = name, timeMillis = System.currentTimeMillis(), sources = "sms")
        suspend fun buttons(name: String, max: Int) = app.repository.suggestions(payment(name)).buttons(max).map { it.key }
        assertEquals(listOf("bills", "food", "rent", "fun"), buttons("Ramesh", 5))
        assertEquals(listOf("bills", "food", "rent", "fun", "transport"), buttons("Uber", 5))
        assertEquals(listOf("bills", "food", "transport"), buttons("Uber", 3))
        app.repository.saveCategory(byKey["food"]!!.copy(archived = true))
        assertEquals(listOf("bills", "rent", "fun"), buttons("Ramesh", 5))
        assertEquals(byKey.size - 1, app.repository.suggestions(payment("Uber")).all.size)
    }

    @Test fun `the notification is silent only when the card can be seen`() = withMainThreadFree {
        app.tracker.onMessage(sms(10, "NO PERMISSION", "635812345600"))
        assertNull(notifications.allNotifications.single().group)

        ShadowSettings.setCanDrawOverlays(true)
        app.tracker.onMessage(sms(250, "RAMESH", "635812345678"))
        assertEquals("silent", notifications.allNotifications.first { it.title() == "₹250 to Ramesh" }.group)
        // Tapping the notification opens the same card.
        val id = payments().first { it.merchant == "Ramesh" }.id
        assertEquals("expnso://popup/$id", shadowOf(notifications.allNotifications.first { it.title() == "₹250 to Ramesh" }.contentIntent).savedIntent.dataString)

        shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(true)
        app.tracker.onMessage(sms(90, "SURESH", "635812345679"))
        assertNull("heard while locked", notifications.allNotifications.first { it.title() == "₹90 to Suresh" }.group)
    }

    @Test fun `the category button files the payment`() = runBlocking {
        app.tracker.onMessage(sms(250, "SWIGGY", "635812345678"))
        val intent = shadowOf(notifications.allNotifications.single().actions.first().actionIntent).savedIntent
        assertEquals(CategoryActionReceiver::class.java.name, intent.component?.className)
        val (payment, _, category) = intent.data!!.pathSegments
        app.tracker.categoriseFromNotification(payment.toLong(), category.toLong())
        assertEquals(food().id, payments().single().categoryId)
    }

    @Test fun `SMS and app notification for one payment count once`() = runBlocking {
        app.tracker.onMessage(gpay(50, "chai@ybl"))
        app.tracker.onMessage(sms(50, "SHARMA TEA", "635812345678"))
        app.tracker.onMessage(sms(50, "SHARMA TEA", "635812345679"))
        assertEquals(2, payments().size)
        val merged = payments().single { "gpay" in it.sources }
        assertEquals("Sharma Tea", merged.merchant)
        assertEquals("635812345678", merged.refNo)
    }

    @Test fun `budget alerts fire once at 70, 80 and 100 percent`() = runBlocking {
        app.repository.seed()
        app.repository.saveCategory(food().copy(budgetPaise = 200_000))
        suspend fun spend(rupees: Int) =
            app.tracker.save(Payment(amountPaise = rupees * 100L, merchant = null, timeMillis = System.currentTimeMillis(), categoryId = food().id, sources = "manual"), false)

        spend(1300); assertEquals(emptyList<String>(), titles("budgets"))
        spend(100); assertEquals(listOf("🍔 Food budget 70% used"), titles("budgets"))
        notifications.allNotifications.size.let { app.getSystemService(NotificationManager::class.java).cancelAll() }
        spend(100); assertEquals(emptyList<String>(), titles("budgets"))
        spend(100); assertEquals(listOf("🍔 Food budget 80% used"), titles("budgets"))
        spend(500); assertEquals(listOf("🍔 Food budget exceeded"), titles("budgets"))
    }

    @Test fun `self transfers and ignored payments leave the overall budget alone`() = runBlocking {
        app.repository.seed()
        app.settings.setOverallBudget(100_000)
        val self = app.repository.categories.first().first { it.key == "transfer" }
        val now = System.currentTimeMillis()
        app.tracker.save(Payment(amountPaise = 500_000, merchant = null, timeMillis = now, categoryId = self.id, sources = "manual"), false)
        val id = app.repository.save(Payment(amountPaise = 90_000, merchant = null, timeMillis = now, sources = "manual"))
        app.tracker.setIgnored(id, true)
        assertEquals(0L, app.repository.budgetStatuses().single().spentPaise)
        assertTrue(titles("budgets").isEmpty())
    }

    @Test fun `import skips known payments, including ones marked not an expense`() = runBlocking {
        val inbox = listOf(sms(250, "SWIGGY", "635812345678"), sms(90, "RAMESH", "635812345679"))
        app.tracker.onMessage(inbox[1])
        app.tracker.setIgnored(payments().single().id, true)
        assertEquals(1, app.tracker.import(inbox))
        assertEquals(0, app.tracker.import(inbox))
        assertEquals(food().id, payments().single().categoryId)
    }

    @Test fun `a choice is remembered and can file known shops without asking`() = runBlocking {
        app.tracker.onMessage(sms(90, "RAMESH STORE", "635812345671"))
        app.tracker.categorise(payments().single().id, food().id, false)
        app.settings.setAutoFile(true)
        app.tracker.onMessage(sms(70, "RAMESH STORE", "635812345672"))
        assertTrue(payments().all { it.categoryId == food().id })
    }

    @Test fun `one choice can file every waiting payment to the same shop`() = runBlocking {
        app.tracker.onMessage(sms(90, "RAMESH STORE", "635812345671"))
        app.tracker.onMessage(sms(70, "RAMESH STORE", "635812345672"))
        app.tracker.onMessage(sms(60, "SOMEONE ELSE", "635812345673"))
        app.tracker.categorise(payments().last().id, food().id, true)
        assertEquals(1, payments().count { it.categoryId == null })
    }

    @Test fun `backup restores everything and rejects other files`() = runBlocking {
        app.tracker.onMessage(sms(250, "SWIGGY", "635812345678"))
        app.tracker.categorise(payments().single().id, food().id, false)
        app.settings.setOverallBudget(500_000)
        app.settings.setFrontCategories(listOf(food().id))
        val before = app.repository.snapshot()
        val json = Backup.toJson(before)
        app.tracker.onMessage(sms(99, "OTHER", "635812345670"))
        app.settings.setOverallBudget(0)
        app.settings.setFrontCategories(null)
        app.repository.restore(Backup.fromJson(json))
        assertEquals(before, app.repository.snapshot())
        assertThrows(Exception::class.java) { Backup.fromJson("{\"a\":1}") }
        assertTrue(Backup.toCsv(before).lines()[1].contains("250,Swiggy,Food"))
    }

    @Test fun `messages that are not payments store nothing`() = runBlocking {
        app.tracker.onMessage(Message("123456 is OTP for txn of INR 500.00 at AMAZON on ICICI Bank Card", SourceKind.SMS, "sms", 0))
        assertNull(payments().firstOrNull())
        assertTrue(notifications.allNotifications.isEmpty())
    }
}
