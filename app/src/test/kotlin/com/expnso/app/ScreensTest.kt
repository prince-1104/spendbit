package com.expnso.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.expnso.app.data.Payment
import com.expnso.core.Merchants
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Opens every screen with sample data. Pictures are written to app/build/screens.
 *
 * One test per class: Compose under Robolectric stops updating the screen from the second test in a process on.
 * The build gives each class its own process (forkEvery).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h1000dp-xhdpi")
abstract class ScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    protected val app get() = compose.activity.app

    protected fun picture(name: String) {
        compose.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Polls with waitForIdle, which also runs work that coroutines post to the main thread; waitUntil does not. */
    protected fun waitFor(text: String) {
        repeat(500) {
            compose.waitForIdle()
            if (compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(20)
        }
        throw AssertionError("\"$text\" did not appear")
    }

    protected fun fill() = runBlocking {
        app.repository.seed()
        val byKey = app.repository.categories.first().associateBy { it.key }
        listOf("food" to 2000, "transport" to 1500, "shopping" to 3000, "groceries" to 4000)
            .forEach { (k, b) -> app.repository.saveCategory(byKey[k]!!.copy(budgetPaise = b * 100L)) }
        app.settings.setOverallBudget(2_500_000)
        val shops = listOf("Swiggy" to 240, "Uber" to 180, "Blinkit" to 420, "Amazon" to 899, "Sharma Tea Stall" to 20, "Netflix" to 199, "Zomato" to 310, "Airtel" to 349, "Apollo Pharmacy" to 260)
        val today = LocalDate.now()
        for (back in 0..150) {
            if (back % 3 == 1) continue
            val (shop, rupees) = shops[(back * 7) % shops.size]
            val category = Merchants.guess(shop)?.let { byKey[it]!!.id } ?: byKey["food"]!!.id
            val at = today.minusDays(back.toLong()).atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            app.repository.save(Payment(amountPaise = (rupees + back % 40) * 100L, merchant = shop, timeMillis = at, categoryId = category.takeIf { back > 3 }, sources = "manual", rawText = "Sent Rs.$rupees.00 From HDFC Bank A/C *1234 To $shop"))
        }
    }

    protected fun tour(prefix: String) {
        fill()
        waitFor("Spent in"); picture("$prefix-home")
        compose.onNodeWithText("Payments").performClick(); waitFor("Search"); picture("$prefix-payments")
        compose.onNodeWithText("Insights").performClick(); waitFor("By category"); picture("$prefix-insights")
        compose.onNodeWithText("Budgets").performClick(); waitFor("Whole month"); picture("$prefix-budgets")
        compose.onNodeWithContentDescription("Settings").performClick(); waitFor("Payment detection"); picture("$prefix-settings")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Home").performClick(); waitFor("Spent in")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("More")); waitFor("More"); picture("$prefix-pending")
        compose.onAllNodesWithText("More").onFirst().performSemanticsAction(SemanticsActions.OnClick) // may sit under the add button
        waitFor("What was this for?"); picture("$prefix-form")
    }
}

class LightScreensTest : ScreenTest() {
    @Test fun tour() = tour("light")
}

@Config(qualifiers = "w400dp-h1000dp-night-xhdpi")
class DarkScreensTest : ScreenTest() {
    @Test fun tour() = tour("dark")
}

@Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f)
class SmallPhoneLargeTextTest : ScreenTest() {
    @Test fun tour() = tour("small")
}

class FirstLaunchTest : ScreenTest() {
    @Test fun `offers to set up detection`() { waitFor("Set up"); picture("empty-home") }
}

class AddExpenseTest : ScreenTest() {
    @Test fun `add an expense by hand`() {
        waitFor("Spent in")
        compose.onNodeWithContentDescription("Add expense").performClick(); waitFor("Paid to")
        compose.onNode(hasSetTextAction() and hasText("Amount")).performTextInput("120.50")
        compose.onNode(hasSetTextAction() and hasText("Paid to")).performTextInput("Auto")
        compose.onNodeWithText("🚕 Transport").performClick()
        compose.onNodeWithText("Save").performScrollTo().performClick()
        waitFor("₹121")
        val saved = runBlocking { app.repository.payments.first().single() }
        assertEquals(12050L, saved.amountPaise)
        assertEquals("Auto", saved.merchant)
    }
}

class FrontCategoriesTest : ScreenTest() {
    @Test fun `swapping a front category in settings changes the home screen`() {
        fill()
        waitFor("Spent in")
        compose.onNodeWithContentDescription("Settings").performClick(); waitFor("Payment detection")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("4. 🔁 Self transfer"))
        compose.onNodeWithText("4. 🔁 Self transfer").performClick(); waitFor("Pick up to 4")
        compose.onNodeWithText("💡 Bills & recharge").performClick(); waitFor("4. 💡 Bills"); picture("front-settings")
        compose.onNodeWithContentDescription("Back").performClick(); waitFor("💡 Bills"); picture("front-home")
    }
}
