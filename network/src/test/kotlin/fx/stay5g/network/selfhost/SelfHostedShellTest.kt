package fx.stay5g.network.selfhost

import android.os.Binder
import android.os.IBinder
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SelfHostedShellTest {
    /** The server itself would run there, but Android 11 has no command to switch with. */
    @Config(sdk = [30])
    @Test fun `unsupported before Android 12, even with a server`() {
        assertEquals(ServerState.Unsupported, stateWith(Binder()))
    }

    @Config(sdk = [31])
    @Test fun `supported from Android 12`() {
        assertEquals(ServerState.NeedsSetup, stateWith(null))
        assertEquals(ServerState.Ready, stateWith(Binder()))
    }

    private fun stateWith(binder: IBinder?) =
        SelfHostedShell(RuntimeEnvironment.getApplication(), CoroutineScope(Job()), MutableStateFlow(binder)).state.value

    /** Nothing in the code calls them: the shell starts one by name, and the other crosses between two app versions. */
    @Test fun `the release build keeps what the server is started with`() {
        val kept = File("consumer-rules.pro").readLines().filter { it.startsWith("-keep class") }.map { it.split(" ")[2] }
        assertEquals(emptyList<String>(), listOf(ServerMain::class.java.name, BinderCarrier::class.java.name) - kept.toSet())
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
