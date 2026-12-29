package fx.stay5g.network.selfhost

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowBinder

@RunWith(RobolectricTestRunner::class)
class ServerReceiverTest {
    private class Server : Binder() {
        var onDeath: IBinder.DeathRecipient? = null

        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) {
            onDeath = recipient
        }
    }

    @After fun tearDown() {
        ServerReceiver.received.value = null
        ShadowBinder.reset()
    }

    @Test fun `a server that dies is let go, so the app sees it`() {
        ShadowBinder.setCallingUid(Process.SHELL_UID)
        val server = Server()
        ServerReceiver().call("sendBinder", null, Bundle().apply { putParcelable(BinderCarrier.KEY, BinderCarrier(server)) })
        assertSame(server, ServerReceiver.received.value)

        server.onDeath?.binderDied()

        assertNull(ServerReceiver.received.value)
    }
}
