package fx.stay5g.app

import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.READ_PHONE_STATE
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import fx.stay5g.app.home.FloatingStepsContent
import fx.stay5g.app.home.HomeAction
import fx.stay5g.app.home.HomeScreen
import fx.stay5g.app.home.HomeViewModel
import fx.stay5g.app.settings.Licence
import fx.stay5g.app.settings.LicenceScreen
import fx.stay5g.app.settings.SettingsScreen
import fx.stay5g.app.settings.sharePhoneReport
import fx.stay5g.app.setup.PairingService
import fx.stay5g.app.setup.SetupAction
import fx.stay5g.app.setup.SetupScreen
import fx.stay5g.app.setup.SetupState
import fx.stay5g.app.setup.askForPairingCode
import fx.stay5g.app.setup.openAboutPhone
import fx.stay5g.app.setup.openDeveloperOptions
import fx.stay5g.app.setup.openWifi
import fx.stay5g.app.setup.openWirelessDebugging
import fx.stay5g.app.setup.seesDeveloperOptions
import fx.stay5g.app.setup.seesUsbDebugging
import fx.stay5g.app.setup.stopAskingForPairingCode
import fx.stay5g.app.speed.FloatingSpeed
import fx.stay5g.app.speed.SPEED_TEST
import fx.stay5g.app.speed.SpeedScreen
import fx.stay5g.network.selfhost.ServerState
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable data object Home : NavKey
@Serializable data object Setup : NavKey
@Serializable data object Speed : NavKey
/** The page called Settings, which is also the name of an Android class. */
@Serializable data object Options : NavKey
@Serializable data class LicenceText(val licence: Licence) : NavKey

@Composable
fun StayApp(app: StayApplication, asked: Int) {
    // Only an activity's context may open other apps.
    val context = LocalContext.current
    val activity = LocalActivity.current
    val home = app.home
    val speed = app.speed
    val backStack = rememberNavBackStack(Home)
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    // A second tap during the transition must not open the screen twice.
    val open: (NavKey) -> Unit = { if (backStack.last() != it) backStack.add(it) }
    LaunchedEffect(asked) { if (asked > 0) backStack.removeAll { it != Home } }
    val askPermission = rememberPermission(READ_PHONE_STATE) {
        home.onAction(HomeAction.PermissionResult)
        speed.look()
    }
    // Focus also returns when the notification shade closes, where battery saver is often switched.
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        if (focused) {
            home.shown()
            app.phone.reArm()
        }
    }
    SafetyNet(home, focused)

    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    fun sideways(direction: Int): ContentTransform =
        (slideInHorizontally(spatial) { it / 8 * direction } + fadeIn(effects)) togetherWith
            (slideOutHorizontally(spatial) { -it / 8 * direction } + fadeOut(effects))

    NavDisplay(
        backStack,
        onBack = back,
        transitionSpec = { sideways(1) },
        popTransitionSpec = { sideways(-1) },
        predictivePopTransitionSpec = { sideways(-1) },
        entryProvider = entryProvider {
            entry<Home> {
                val state by home.state.collectAsStateWithLifecycle()
                // Focus alone isn't enough: its loss can land after stop, when nothing recomposes to end the loop.
                val owner = LocalLifecycleOwner.current
                LaunchedEffect(focused, owner) {
                    if (focused) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { home.watch() }
                }
                HomeScreen(state, home::onAction, askPermission, onSetup = { open(Setup) }, onSpeed = { open(Speed) }, onSettings = { open(Options) })
            }
            entry<Setup> {
                Setup(app, focused, askPermission, back)
            }
            entry<Speed> {
                val state by speed.state.collectAsStateWithLifecycle()
                LaunchedEffect(focused) { if (focused) speed.look() }
                SpeedScreen(
                    state,
                    onStart = {
                        speed.start()
                        // Before the browser opens, so that a refusal can be explained here.
                        if (activity?.float() == true) context.openLink(SPEED_TEST) else speed.stop(cannotFloat = true)
                    },
                    onStop = speed::stop,
                    onClear = speed::clear,
                    askPermission,
                    back,
                )
            }
            entry<Options> {
                val state by home.state.collectAsStateWithLifecycle()
                SettingsScreen(
                    state,
                    home::onAction,
                    onReport = { context.sharePhoneReport(home.state.value, it) },
                    onLicence = { open(LicenceText(it)) },
                    onSetup = { open(Setup) },
                    back,
                )
            }
            entry<LicenceText> { LicenceScreen(it.licence, back) }
        },
    )
    val steps by home.state.collectAsStateWithLifecycle()
    val measured by speed.state.collectAsStateWithLifecycle()
    Floating(
        isWanted = { home.state.value.floating != null || speed.state.value.measuring },
        onClosed = { wasOpen ->
            home.onAction(HomeAction.FloatingClosed)
            speed.stop(cannotFloat = !wasOpen)
        },
    ) {
        val purpose = steps.floating
        if (purpose != null) FloatingStepsContent(purpose, steps.sims.find { it.slot == steps.slot }) else FloatingSpeed(measured)
    }
}

@Composable
private fun Setup(app: StayApplication, focused: Boolean, askForPhone: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val home by app.home.state.collectAsStateWithLifecycle()
    val server by app.phone.server.collectAsStateWithLifecycle()
    val hasKey by app.phone.hasKey.collectAsStateWithLifecycle()
    val pairing by PairingService.outcome.collectAsStateWithLifecycle()
    val notifications = remember { context.getSystemService(NotificationManager::class.java) }
    var canNotify by remember { mutableStateOf(notifications.areNotificationsEnabled()) }
    var hasDeveloperOptions by remember { mutableStateOf(context.seesDeveloperOptions()) }
    var usbDebugging by remember { mutableStateOf(context.seesUsbDebugging()) }
    var onWifi by remember { mutableStateOf(context.hasWifi()) }
    val askForNotifications = rememberPermission(POST_NOTIFICATIONS) {}
    // Nothing announces these. A command on a computer even changes one while the page just stays there.
    LaunchedEffect(focused) {
        while (focused) {
            canNotify = notifications.areNotificationsEnabled()
            hasDeveloperOptions = context.seesDeveloperOptions()
            usbDebugging = context.seesUsbDebugging()
            onWifi = context.hasWifi()
            delay(1.seconds)
        }
    }
    LaunchedEffect(focused, server) { if (focused && server == ServerState.Ready) context.stopAskingForPairingCode() }
    SetupScreen(
        SetupState(
            needsPhone = home.needsPhonePermission,
            server = server,
            canPair = app.phone.canPair,
            canNotify = canNotify,
            hasDeveloperOptions = hasDeveloperOptions || hasKey,
            usbDebugging = usbDebugging,
            onWifi = onWifi,
            pairing = pairing,
            oneTap = home.oneTap,
        ),
        onAction = {
            when (it) {
                SetupAction.AllowPhone -> askForPhone()
                SetupAction.AllowNotifications -> askForNotifications()
                SetupAction.OpenAboutPhone -> context.openAboutPhone()
                SetupAction.OpenWifi -> context.openWifi()
                SetupAction.OpenWirelessDebugging -> {
                    context.askForPairingCode()
                    context.openWirelessDebugging()
                }
                SetupAction.OpenDeveloperOptions -> context.openDeveloperOptions()
                SetupAction.TurnDebuggingOff -> app.phone.turnDebuggingOff()
                SetupAction.OpenDebuggingSettings -> context.openWirelessDebugging()
            }
        },
        onBack,
    )
}

/** Starts it from the open app, because Android can refuse that later. */
@Composable
private fun SafetyNet(home: HomeViewModel, focused: Boolean) {
    val context = LocalContext.current
    val state by home.state.collectAsStateWithLifecycle()
    val isNeeded by remember(home) { home.safetyNet.map { it != null } }.collectAsStateWithLifecycle(false)
    LaunchedEffect(focused, isNeeded) { if (focused && isNeeded) context.startSafetyNet() }

    // It works without the permission too, only unseen. Not asked during a check, where it could cover the network screen.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) {}
    val canAsk = focused && isNeeded && !state.checking && !asked
    LaunchedEffect(canAsk) {
        if (canAsk && context.checkSelfPermission(POST_NOTIFICATIONS) != PERMISSION_GRANTED) {
            asked = true
            launcher.launch(POST_NOTIFICATIONS)
        }
    }
}

/** Asks for [permission], or opens the app's settings once Android no longer shows the question. */
@Composable
private fun rememberPermission(permission: String, onResult: () -> Unit): () -> Unit {
    val activity = LocalActivity.current
    val context = LocalContext.current
    var couldExplain by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) { allowed ->
        val canExplain = activity?.shouldShowRequestPermissionRationale(permission) == true
        if (!allowed && !couldExplain && !canExplain) {
            context.openAppInfo()
        }
        onResult()
    }
    return {
        couldExplain = activity?.shouldShowRequestPermissionRationale(permission) == true
        launcher.launch(permission)
    }
}

/** In its own task, so that the app's icon still leads to the app. */
fun Context.openAppInfo() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

fun Context.openLink(url: String) {
    try {
        // In its own task, because this one may be a small window by now.
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No browser. There is nothing better to open.
    }
}
