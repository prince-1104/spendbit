package com.expnso.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.expnso.app.data.Payment
import com.expnso.app.popup.PopupActivity
import com.expnso.app.popup.PopupLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.io.File

/** One test per class, see [ScreenTest]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class PopupTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: ExpnsoApp = ApplicationProvider.getApplicationContext()

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(500) { compose.waitForIdle(); if (condition()) return; Thread.sleep(20) }
        throw AssertionError("did not happen: $what")
    }

    private fun ActivityScenario<PopupActivity>.picture(name: String) = onActivity { a ->
        val v = a.window.decorView
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap).apply { drawColor(0xFF9FB4C7.toInt()) })
        File("build/screens/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `two payments are answered one after the other`() {
        val (first, second) = runBlocking {
            app.repository.seed()
            val food = app.repository.categories.first().first { it.key == "food" }
            app.repository.saveCategory(food.copy(budgetPaise = 200_000))
            listOf("Sharma Restaurant" to 25_000L, "Apollo Pharmacy" to 9_900L).map { (name, paise) ->
                app.repository.save(Payment(amountPaise = paise, merchant = name, timeMillis = System.currentTimeMillis(), sources = "sms"))
            }
        }
        fun payment(id: Long) = runBlocking { app.repository.payment(id)!! }
        val scenario = ActivityScenario.launch<PopupActivity>(PopupLauncher.intent(app, first))
        waitUntil("first card") { has("₹250") && has("Sharma Restaurant") }
        listOf("Food", "Transport", "Shopping", "Self transfer").forEach { assertTrue(it, has(it)) }
        assertTrue("others start folded", !has("Groceries"))
        scenario.picture("popup-front")
        compose.onNodeWithText("More categories").performClick()
        waitUntil("expanded") { has("Groceries") }
        scenario.picture("popup-expanded")

        lateinit var activity: PopupActivity
        scenario.onActivity {
            activity = it
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, PopupLauncher.intent(app, second))
        }
        waitUntil("second is waiting") { has("1 more") }

        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Food").performClick()
        repeat(100) { if (!has("₹250 of ₹2,000 used")) { compose.mainClock.advanceTimeBy(32); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) } }
        assertTrue(has("₹250 of ₹2,000 used"))
        compose.mainClock.advanceTimeBy(700)
        scenario.picture("popup-back")
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(2_500) // the back stays up for a moment, then the next card comes

        waitUntil("second card") { has("₹99") }
        assertEquals("Food", runBlocking { app.repository.category(payment(first).categoryId!!)!!.name })
        compose.onNodeWithText("Later").performClick()
        waitUntil("closed") { activity.isFinishing }
        assertEquals(null, payment(second).categoryId)
    }
}

/** The card as it appears by itself after a payment: a window over the app on screen, without an activity. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class PopupOverlayTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: ExpnsoApp = ApplicationProvider.getApplicationContext()

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(500) { compose.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); if (condition()) return; Thread.sleep(20) }
        throw AssertionError("did not happen: $what")
    }

    @Test fun `the card opens over other apps, files the payment and goes away`() {
        ShadowSettings.setCanDrawOverlays(true)
        val id = runBlocking {
            app.repository.seed()
            app.repository.save(Payment(amountPaise = 25_000, merchant = "Sharma Restaurant", timeMillis = System.currentTimeMillis(), sources = "sms"))
        }
        val shown = CoroutineScope(Dispatchers.Default).async { app.popup.show(id) }
        waitUntil("card") { has("Sharma Restaurant") }
        assertTrue(runBlocking { shown.await() })
        assertEquals("no activity is involved", null, shadowOf(app).nextStartedActivity)

        val windows = WindowInspector.getGlobalWindowViews()
        val card = windows.single()
        assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, (card.layoutParams as WindowManager.LayoutParams).type)
        val bitmap = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
        card.draw(Canvas(bitmap).apply { drawColor(0xFF9FB4C7.toInt()) })
        File("build/screens/popup-overlay.png").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        compose.onNodeWithText("Transport").performClick()
        waitUntil("filed") { runBlocking { app.repository.payment(id)!!.categoryId } != null }
        waitUntil("answer") { has("Saved") }
        compose.mainClock.advanceTimeBy(2_500) // the answer stays up for a moment
        waitUntil("closed") { !card.isAttachedToWindow }
    }
}
