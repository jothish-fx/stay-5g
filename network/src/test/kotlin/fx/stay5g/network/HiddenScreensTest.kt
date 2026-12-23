package fx.stay5g.network

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HiddenScreensTest {
    private val tried = mutableListOf<String>()

    private fun phone(start: (attempt: Int) -> Unit): Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun startActivity(intent: Intent) {
            tried += intent.component!!.className
            start(tried.size)
        }
    }

    @Test fun `opens the first screen that works and stops`() {
        assertTrue(openHiddenScreen(phone {}))
        assertEquals(listOf("com.android.phone.settings.RadioInfo"), tried)
    }

    @Test fun `moves on when a screen is blocked or missing`() {
        assertTrue(openHiddenScreen(phone { if (it == 1) throw SecurityException() else if (it == 2) throw ActivityNotFoundException() }))
        assertEquals(3, tried.size)
    }

    @Test fun `says so when the phone has none`() {
        assertFalse(openHiddenScreen(phone { throw ActivityNotFoundException() }))
        assertEquals(3, tried.size)
    }
}
