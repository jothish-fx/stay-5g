package fx.stay5g.app.setup

import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import fx.stay5g.app.StayApplication
import fx.stay5g.app.home.FakePhone
import fx.stay5g.network.adb.Pairing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class FakeApplication : StayApplication() {
    override val phone = FakePhone()
}

@RunWith(RobolectricTestRunner::class)
@Config(application = FakeApplication::class)
class PairingServiceTest {
    private val app = RuntimeEnvironment.getApplication() as FakeApplication
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val shown get() = notifications.activeNotifications.single().notification
    private val text get() = shown.extras.getString(Notification.EXTRA_TEXT).orEmpty()

    private val title get() = shown.extras.getString(Notification.EXTRA_TITLE).orEmpty()

    /** What Android does with what the person types into the notification. */
    private fun reply(code: String) {
        val action = shown.actions.single()
        val intent = Intent(shadowOf(action.actionIntent).savedIntent)
        RemoteInput.addResultsToIntent(action.remoteInputs, intent, Bundle().apply { putCharSequence(action.remoteInputs.single().resultKey, code) })
        val service = Robolectric.buildService(PairingService::class.java, intent).create().startCommand(0, 1)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("it ends by itself", shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun `it asks for the code in a notification that a locked phone doesn't show`() {
        app.askForPairingCode()
        assertEquals(Notification.VISIBILITY_SECRET, shown.visibility)
        assertTrue(shown.timeoutAfter > 0)
        assertEquals("Enter code", shown.actions.single().title)
    }

    @Test fun `the right code sets it up`() {
        app.askForPairingCode()
        reply("123456")
        assertEquals(listOf("123456"), app.phone.codes)
        assertEquals(Pairing.Done, PairingService.outcome.value)
        assertTrue("Android's own page doesn't lead back", "go back to Stay 5G" in text)
        assertTrue(shown.actions.isNullOrEmpty())
    }

    @Test fun `the title says how far it is`() {
        app.askForPairingCode()
        assertEquals("Waiting for your code", title)
        listOf(Pairing.WrongCode, Pairing.CodeGone, Pairing.DebuggingOff).forEach {
            app.phone.pairing = it
            reply("111111")
            assertEquals("$it", "Type the code again", title)
        }
        app.phone.pairing = Pairing.Failed
        reply("123456")
        assertEquals("Pairing did not work", title)
        app.askForPairingCode()
        app.phone.pairing = Pairing.Done
        reply("123456")
        assertEquals("One-tap is ready", title)
    }

    @Test fun `it doesn't pop up over the switch to turn on`() {
        app.askForPairingCode()
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, notifications.getNotificationChannel(shown.channelId).importance)
    }

    @Test fun `it leads back to the page that was open`() {
        app.askForPairingCode()
        val intent = shadowOf(shown.contentIntent).savedIntent
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue("without a second copy of the app", intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
    }

    @Test fun `a wrong code can be typed again`() {
        app.phone.pairing = Pairing.WrongCode
        app.askForPairingCode()
        reply("111111")
        assertTrue("did not work" in text)
        app.phone.pairing = Pairing.Done
        reply("123456")
        assertEquals(listOf("111111", "123456"), app.phone.codes)
        assertEquals(Pairing.Done, PairingService.outcome.value)
    }

    @Test fun `another code doesn't help when the phone refuses`() {
        app.phone.pairing = Pairing.Refused
        app.askForPairingCode()
        reply("123456")
        assertTrue(shown.actions.isNullOrEmpty())
        assertTrue("the help is in the app, not in the shade", "Open Stay 5G" in text)
    }

    @Test fun `asking again forgets how it went`() {
        app.phone.pairing = Pairing.CodeGone
        app.askForPairingCode()
        reply("123456")
        assertEquals(Pairing.CodeGone, PairingService.outcome.value)
        app.askForPairingCode()
        assertEquals(null, PairingService.outcome.value)
    }

    @Test fun `it says something else for each way it can go`() {
        assertEquals(Pairing.entries.size, Pairing.entries.map { it.words }.distinct().size)
        assertFalse(app.getString(Pairing.Done.words).isBlank())
    }
}
