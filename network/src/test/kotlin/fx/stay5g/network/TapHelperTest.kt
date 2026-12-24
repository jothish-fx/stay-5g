package fx.stay5g.network

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private const val OTHER = "com.other/.Reader"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TapHelperTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val me = ComponentName(app, ScreenHelper::class.java)
    private val running = MutableStateFlow<RunningHelper?>(null)
    private val picked = mutableListOf<Boolean>()
    private var hold: CompletableDeferred<Unit>? = null

    private var enabled: String?
        get() = Settings.Secure.getString(app.contentResolver, ENABLED_ACCESSIBILITY_SERVICES)
        set(value) { Settings.Secure.putString(app.contentResolver, ENABLED_ACCESSIBILITY_SERVICES, value) }

    /** Android's part: it starts and stops the service after the setting changes. */
    private val service = object : RunningHelper {
        override suspend fun pick(slot: Int, fiveGOnly: Boolean): Picked {
            picked += fiveGOnly
            hold?.await()
            return Picked.Yes
        }

        override fun disableSelf() {
            enabled = enabled.withoutService(me)
            running.value = null
        }
    }

    private fun allowed() = shadowOf(app).grantPermissions(WRITE_SECURE_SETTINGS)

    private fun TestScope.androidStartsIt() = backgroundScope.launch {
        while (true) {
            kotlinx.coroutines.delay(10)
            if (running.value == null && me.flattenToString() in enabled.orEmpty()) running.value = service
        }
    }

    @Test fun `it is on only while it picks, and leaves other services alone`() = runTest {
        allowed()
        enabled = OTHER
        hold = CompletableDeferred()
        androidStartsIt()
        val result = async { TapHelper(app, running).pick(1, true) }
        testScheduler.advanceTimeBy(100)
        assertEquals("$OTHER:${me.flattenToString()}", enabled)
        hold!!.complete(Unit)
        assertEquals(Picked.Yes, result.await())
        assertEquals(listOf(true), picked)
        assertEquals(OTHER, enabled)
    }

    @Test fun `it goes off again when the switch is cut short`() = runTest {
        allowed()
        hold = CompletableDeferred()
        androidStartsIt()
        val switch = launch { TapHelper(app, running).pick(0, true) }
        testScheduler.advanceTimeBy(100)
        switch.cancel()
        runCurrent()
        assertNull(running.value)
        assertEquals("", enabled)
    }

    @Test fun `when Android doesn't start it, nothing is picked and nothing stays on`() = runTest {
        allowed()
        enabled = OTHER
        assertEquals(Picked.No, TapHelper(app, running).pick(0, true))
        assertEquals(OTHER, enabled)
    }

    @Test fun `what a crash left on goes off when the app starts again`() {
        allowed()
        enabled = "$OTHER:${me.flattenToString()}"
        TapHelper(app, running)
        assertEquals(OTHER, enabled)
    }

    @Test fun `without the permission it changes nothing`() = runTest {
        enabled = OTHER
        val helper = TapHelper(app, running)
        assertEquals(HelperState.Off, helper.state.value)
        assertEquals(Picked.No, helper.pick(0, true))
        assertEquals(OTHER, enabled)
    }

    @Test fun `turned on by hand it needs no permission, and stays on`() = runTest {
        enabled = "$OTHER:${me.flattenToString()}"
        running.value = service
        val helper = TapHelper(app, running)
        assertEquals(HelperState.On, helper.state.value)
        assertEquals(Picked.Yes, helper.pick(1, true))
        assertEquals(listOf(true), picked)
        assertEquals("$OTHER:${me.flattenToString()}", enabled)
        assertEquals(service, running.value)
    }

    @Test fun `turned on by hand it gets time to start, such as after a restart`() = runTest {
        enabled = me.flattenToShortString()
        val helper = TapHelper(app, running)
        val result = async { helper.pick(0, true) }
        testScheduler.advanceTimeBy(3_000)
        running.value = service
        assertEquals(Picked.Yes, result.await())
        assertEquals(HelperState.On, helper.state.value)
    }

    @Test fun `on but not running, it is stuck until it runs again`() = runTest {
        enabled = me.flattenToString()
        val helper = TapHelper(app, running)
        assertEquals(Picked.No, helper.pick(0, true))
        assertEquals(HelperState.Stuck, helper.state.value)
        running.value = service
        helper.refresh()
        assertEquals(HelperState.On, helper.state.value)
    }

    @Test fun `turning it on and off by hand is seen on return`() {
        val helper = TapHelper(app, running)
        enabled = me.flattenToString()
        helper.refresh()
        assertEquals(HelperState.On, helper.state.value)
        enabled = ""
        helper.refresh()
        assertEquals(HelperState.Off, helper.state.value)
    }

    @Test fun `Android's floating icon is noticed`() {
        val helper = TapHelper(app, running)
        Settings.Secure.putString(app.contentResolver, "accessibility_button_targets", "$OTHER:${me.flattenToString()}")
        helper.refresh()
        assertTrue(helper.showsIcon.value)
        Settings.Secure.putString(app.contentResolver, "accessibility_button_targets", OTHER)
        helper.refresh()
        assertFalse(helper.showsIcon.value)
    }

    @Test fun `with the permission it no longer stays on`() = runTest {
        enabled = "$OTHER:${me.flattenToString()}"
        running.value = service
        val helper = TapHelper(app, running)
        assertTrue(helper.setUp { if (it.startsWith("pm grant")) allowed(); ShellResult(0, "null") })
        assertNull(running.value)
        assertEquals(OTHER, enabled)
        assertEquals(HelperState.OnDemand, helper.state.value)
    }

    @Test fun `with a permission from a computer it goes off when the person comes back`() {
        enabled = "$OTHER:${me.flattenToString()}"
        running.value = service
        val helper = TapHelper(app, running)
        allowed()
        helper.refresh()
        assertEquals(OTHER, enabled)
        assertEquals(HelperState.OnDemand, helper.state.value)
    }

    @Test fun `coming back to the app during a switch leaves it on`() = runTest {
        allowed()
        hold = CompletableDeferred()
        androidStartsIt()
        val helper = TapHelper(app, running)
        val result = async { helper.pick(0, true) }
        testScheduler.advanceTimeBy(100)
        helper.refresh()
        assertEquals(me.flattenToString(), enabled)
        hold!!.complete(Unit)
        assertEquals(Picked.Yes, result.await())
    }

    @Test fun `setting it up asks the shell once and takes its icon off the screen`() = runTest {
        val short = me.flattenToShortString()
        val lists = mutableMapOf("accessibility_button_targets" to short, "accessibility_direct_access_target_service" to "$OTHER:$short")
        val helper = TapHelper(app, running)
        val done = helper.setUp { command ->
            val words = command.split(" ")
            when {
                command.startsWith("pm grant") -> allowed().let { ShellResult(0, "") }
                words[1] == "get" -> ShellResult(0, "${lists[words[3]]}\n")
                else -> ShellResult(0, "").also { lists[words[3]] = words[4].trim('\'') }
            }
        }
        assertTrue(done)
        assertEquals(HelperState.OnDemand, helper.state.value)
        assertEquals(mapOf("accessibility_button_targets" to "", "accessibility_direct_access_target_service" to OTHER), lists)
    }

    @Test fun `setting it up fails when the phone refuses`() = runTest {
        assertFalse(TapHelper(app, running).setUp { ShellResult(255, "") })
        assertFalse(TapHelper(app, running).setUp { null })
    }

    @Test fun `turning debugging off needs the permission`() {
        val all = listOf("development_settings_enabled", "adb_enabled", "adb_wifi_enabled")
        all.forEach { Settings.Global.putInt(app.contentResolver, it, 1) }
        val helper = TapHelper(app, running)
        helper.turnDebuggingOff()
        assertEquals(listOf(1, 1, 1), all.map { Settings.Global.getInt(app.contentResolver, it) })
        allowed()
        helper.turnDebuggingOff()
        assertEquals(listOf(0, 0, 0), all.map { Settings.Global.getInt(app.contentResolver, it) })
    }

    @Test fun `it finds itself in a list however Android wrote it`() {
        assertEquals(OTHER, "${me.flattenToShortString()}:$OTHER".withoutService(me))
        assertEquals("", "null".withoutService(me))
        assertEquals("", null.withoutService(me))
    }
}
