package com.islamws.bab

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class MenusTest {

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun all(view: View): List<View> =
        listOf(view) + if (view is ViewGroup) (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()

    private fun shown(): List<View> = all(ShadowDialog.getLatestDialog().window!!.decorView)

    private fun label(text: String): View? = shown().firstOrNull { it is TextView && it.text.toString() == text }

    /** The card a row's words are in: words, their column, the row, the card. */
    private fun cardOf(text: String): Any? = label(text)!!.parent.parent.parent

    @Test
    fun rowsShareACardUntilAGap() {
        Panel.sheet(activity()).row("One") {}.row("Two") {}.gap().row("Three") {}.show()
        assertTrue(cardOf("One") === cardOf("Two"))
        assertFalse(cardOf("One") === cardOf("Three"))
    }

    @Test
    fun aTileClosesTheMenuAndThenActs() {
        var openWhenRun = true
        Panel.sheet(activity()).tiles(
            listOf(Panel.Tile("Copy", R.drawable.ic_copy) { openWhenRun = ShadowDialog.getLatestDialog().isShowing })
        ).show()
        (label("Copy")!!.parent as View).performClick()
        assertFalse(openWhenRun)
    }

    @Test
    fun theFirstAnswerOnlyClosesAndTheSecondActs() {
        var yes = 0
        val activity = activity()
        Panel.sheet(activity).buttons("Not now", "Save") { yes++ }.show()
        label("Not now")!!.performClick()
        assertEquals(0, yes)
        assertFalse(ShadowDialog.getLatestDialog().isShowing)
        Panel.sheet(activity).buttons("Not now", "Save") { yes++ }.show()
        label("Save")!!.performClick()
        assertEquals(1, yes)
    }

    @Test
    fun theChoiceInUseIsATickAndNotAWord() {
        Panel.sheet(activity()).row("Google", trailing = "Used") {}.row("Bing") {}.show()
        assertEquals(null, label("Used"))
        assertNotNull(shown().firstOrNull { it.contentDescription != null && it.contentDescription.toString() == Lang.t("Used") })
        assertTrue(Panel.marksChosen("✓"))
        assertFalse(Panel.marksChosen("On"))
        assertFalse(Panel.marksChosen(null))
    }
}
