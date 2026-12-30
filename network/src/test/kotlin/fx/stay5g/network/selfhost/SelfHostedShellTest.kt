package fx.stay5g.network.selfhost

import android.os.Binder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SelfHostedShellTest {
    @Test fun `unsupported before Android 12`() {
        assertEquals(ServerState.Unsupported, serverState(Binder(), supported = false))
    }

    @Test fun `needs setup when no binder`() {
        assertEquals(ServerState.NeedsSetup, serverState(null, supported = true))
    }

    @Test fun `ready when a live binder is held`() {
        assertEquals(ServerState.Ready, serverState(Binder(), supported = true))
    }

    @Test fun `launch command starts a detached server from the apk`() {
        val command = serverLaunchCommand("/data/app/base.apk", "fx.stay5g")
        assertTrue("classpath", "CLASSPATH='/data/app/base.apk'" in command)
        assertTrue("app_process", "app_process" in command)
        assertTrue("main class", "fx.stay5g.network.selfhost.ServerMain" in command)
        assertTrue("authority", "--authority='fx.stay5g.server'" in command)
        assertTrue("package", "--package='fx.stay5g'" in command)
        assertTrue("detached", command.startsWith("trap '' HUP; setsid ") && command.trimEnd().endsWith("&"))
    }
}
