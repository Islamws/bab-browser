package com.islamws.bab

import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The new-tab page, with its clock, is on the screen of a blank tab after
 * going to another tab and back. Changing tabs used to take it off the screen
 * for good, so the clock was gone until Bab was started again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class NewTabPageStaysTest {

    private fun call(target: Any, name: String, vararg args: Any?): Any? {
        val m = target.javaClass.declaredMethods.first { it.name == name && it.parameterCount == args.size }
        m.isAccessible = true
        return m.invoke(target, *args)
    }

    @Test
    fun theClockPageComesBackAfterChangingTabs() {
        Prefs.init(org.robolectric.RuntimeEnvironment.getApplication())
        Prefs.whatsNewSeen = WhatsNew.VERSION
        Prefs.tourSeen = GestureTour.VERSION
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val container = activity.findViewById<ViewGroup>(R.id.webContainer)
        fun pageShowing(): Boolean {
            val field = MainActivity::class.java.getDeclaredField("newTabPage").apply { isAccessible = true }
            val page = field.get(activity) as? NewTabPage ?: return false
            val view = page.view()
            return view.parent === container && view.visibility == View.VISIBLE &&
                container.indexOfChild(view) == container.childCount - 1
        }
        assertTrue("blank first tab shows the page", pageShowing())
        // A second blank tab, then back to the first: each change of tab
        // empties the page area.
        call(activity, "newTab", null, true, false, Spaces.MAIN)
        call(activity, "selectTab", 0)
        call(activity, "updateChrome")
        assertTrue("the page is back on the screen", pageShowing())
        call(activity, "selectTab", 1)
        call(activity, "updateChrome")
        assertTrue(pageShowing())
        assertEquals(2, (MainActivity::class.java.getDeclaredField("tabs").apply { isAccessible = true }.get(activity) as List<*>).size)
        Prefs.whatsNewSeen = 0
        Prefs.tourSeen = 0
    }
}
