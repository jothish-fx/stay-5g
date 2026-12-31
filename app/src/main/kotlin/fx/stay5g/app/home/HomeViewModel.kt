package fx.stay5g.app.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fx.stay5g.app.Phone
import fx.stay5g.app.Store
import fx.stay5g.app.USUALLY_UNDONE_AFTER
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.network.Connection
import fx.stay5g.network.SwitchResult
import fx.stay5g.network.selfhost.ServerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Long enough for a lift or a tunnel. The texts say it too. */
private val NO_SERVICE_FOR = 3.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val phone: Phone, private val store: Store) : ViewModel() {
    private val current = MutableStateFlow(HomeState())
    private var looking: Job? = null
    private var lookingAgain: Job? = null
    private var switching: Job? = null

    /** Whether the person already knows that a switch from before was never finished. */
    private var toldUnfinished = false

    /** The connection is only watched while the screen is showing, and read afresh each time it comes back. */
    val state: StateFlow<HomeState> = current
        .map { it.slot to it.needsPhonePermission }
        .distinctUntilChanged()
        .flatMapLatest { (slot) -> combine(phone.connection(slot), phone.weak5g(slot), ::Pair) }
        .combine(current) { (connection, weak), state -> state.copy(connection = connection, weak5g = weak) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), HomeState())

    init {
        viewModelScope.launch {
            var before: ServerState? = null
            phone.server.collect { server ->
                // Only when it dies, never while it stays down, or a refused key would be tried over and over.
                // Launched, because re-arming takes seconds.
                if (before == ServerState.Ready && server == ServerState.NeedsSetup && phone.hasKey.value) launch { phone.reArm() }
                before = server
                if (server == ServerState.Ready) launch { store.setServerWasReady() }
                current.update {
                    it.copy(
                        route = if (server == ServerState.Ready) Route.OneTap else Route.HiddenScreen,
                        canSetUpOneTap = server != ServerState.Unsupported,
                    )
                }
                look()
            }
        }
    }

    init {
        // On its own, so that a change of the key doesn't read the phone again.
        viewModelScope.launch {
            combine(phone.server, phone.hasKey, phone.lastReArm, ::oneTap).collect { oneTap ->
                current.update { it.copy(oneTap = oneTap) }
            }
        }
    }

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.StayOn5g -> switch(on = true)
            HomeAction.Automatic -> switch(on = false)
            HomeAction.Allow5g -> allow5g()
            is HomeAction.CallsOver5g -> setCallsOver5g(action.on)
            HomeAction.ConfirmedOff -> {
                val slot = current.value.slot
                viewModelScope.launch { settle(slot, held = null, notice = null) }
            }
            is HomeAction.OpenHiddenScreen -> openHiddenScreen(action.purpose)
            HomeAction.Returned -> look()
            is HomeAction.PickSim -> pickSim(action.slot)
            HomeAction.PermissionResult -> {
                current.update { it.copy(notice = it.notice.takeIf { notice -> notice != Notice.NeedsPermission }) }
                look()
            }
            HomeAction.FloatingClosed -> current.update { it.copy(floating = null) }
            HomeAction.DismissNotice -> current.update { it.copy(notice = null) }
        }
    }

    /**
     * For the Quick Settings tile. Switches to the other mode, after reading which one the phone has now.
     *
     * True when the app should open: to show the check, which needs the app in front, or what went wrong.
     */
    suspend fun toggle(): Boolean {
        look()
        looking?.join()
        val now = current.value
        if (now.checking || now.isOn == true) {
            switch(on = false)
            switching?.join()
            return current.value.held != false
        }
        if (now.isOn == false) switch(on = true)
        return true
    }

    /** The app itself came to the front. */
    fun shown() = onAction(HomeAction.Returned)

    /** Reads the phone again now and then, for changes made outside the app. Runs while the screen shows. */
    suspend fun watch() {
        while (true) {
            delay(10.seconds)
            look()
            // The next look would cancel a slow one.
            looking?.join()
        }
    }

    private val gaveUp = MutableStateFlow(false)

    /**
     * Null when no SIM is on 5G only, or when nothing can switch and the server never ran here: without a setup, the
     * notification could stay for good. Both are saved, so a dead server isn't asked.
     *
     * It goes by the same [HomeState.route] as [keepSafe], so [SafetyNet.On] is only said while that watches.
     */
    val safetyNet: Flow<SafetyNet?> = combine(store.mayBeOnSlots, current.map { it.route }, gaveUp, store.serverWasReady) { slots, route, failed, wasReady ->
        when {
            // A moment of null stops the service.
            slots.isEmpty() -> null
            route != Route.OneTap -> SafetyNet.CantSwitchBack.takeIf { wasReady }
            failed -> SafetyNet.Failed
            else -> SafetyNet.On
        }
    }.distinctUntilChanged()

    /** Goes back to Automatic after minutes without service. Only works while something runs it. */
    suspend fun keepSafe() = combine(store.mayBeOnSlots, current) { slots, now ->
        // A check has an end of its own.
        slots.takeUnless { now.checking || now.route == Route.HiddenScreen }.orEmpty()
    }.distinctUntilChanged().collectLatest { slots ->
        coroutineScope {
            for (slot in slots) launch {
                phone.connection(slot).collectLatest {
                    gaveUp.value = false
                    if (it == Connection.NoService) switchBackLater(slot)
                }
            }
        }
    }

    /** Stopped from outside as soon as there is service, or the SIM is on Automatic. */
    private suspend fun switchBackLater(slot: Int) {
        repeat(3) {
            do {
                while (!phone.canSearch(slot)) delay(10.seconds)
                phone.waitAwake(NO_SERVICE_FOR)
            } while (!phone.canSearch(slot))
            while (phone.isInCall()) delay(1.seconds)
            switching?.join()
            store.setSlot(slot)
            look()
            looking?.join()
            // It may have been changed outside the app.
            if (!store.mayBeOn(slot)) return
            switch(on = false, lostService = true)
            switching?.join()
        }
        gaveUp.value = true
    }

    private fun switch(on: Boolean, lostService: Boolean = false) {
        // Without it, the SIM's slot is only a guess.
        if (!phone.canRead()) {
            current.update { it.copy(notice = Notice.NeedsPermission) }
            return
        }
        looking?.cancel()
        lookingAgain?.cancel()
        // The newest request wins, even over one that hasn't reached the phone yet.
        switching?.cancel()
        val slot = current.value.slot
        current.update { it.copy(checking = on, notice = null, showCallWarning = on || it.showCallWarning) }
        switching = viewModelScope.launch {
            store.setSlot(slot)
            val unconfirmedBefore = store.unconfirmed(slot)
            val mayBeOnBefore = store.mayBeOn(slot)
            var stillBlocked = false
            if (on) {
                // Saved first, so the next start can explain what happened if the app dies during the check.
                store.setUnconfirmed(slot, true)
                store.setMayBeOn(slot, true)
                // Asking for 5G only means wanting 5G more than the battery it costs. During a call, nothing will change.
                if (!phone.isInCall()) {
                    stillBlocked = phone.is5gBlocked(slot) == true && phone.allow5g(slot) != true
                    current.update { it.copy(blocked5g = stillBlocked) }
                }
            }
            var result = if (on) phone.stayOn5g(slot) else phone.automatic(slot)
            // An earlier check was cut short, so its timer may still have to undo it.
            if ((result == SwitchResult.NeedsSetup || result == SwitchResult.InCall) && unconfirmedBefore) result = SwitchResult.LostControl
            when (result) {
                SwitchResult.Cancelled -> Unit
                SwitchResult.Confirmed -> settle(slot, held = true, Notice.Confirmed)
                SwitchResult.Restored -> settle(slot, held = false, Notice.SwitchedBack.takeIf { lostService })
                SwitchResult.NoService -> settle(slot, held = false, if (stillBlocked) Notice.StillBlocked else Notice.NoService)
                SwitchResult.Refused -> settle(slot, held = false, Notice.Refused)
                SwitchResult.SwitchUndone -> settle(slot, held = false, Notice.SwitchUndone)
                // Ignoring "5G only" leaves it off. Ignoring "automatic" leaves it on.
                SwitchResult.Ignored -> settle(slot, held = !on, Notice.Ignored)
                SwitchResult.ScreenUnsure -> settle(slot, held = true, Notice.ScreenUnsure)
                SwitchResult.Retrying, SwitchResult.LostControl -> {
                    if (result == SwitchResult.Retrying) {
                        store.setUnconfirmed(slot, true)
                        store.setMayBeOn(slot, true)
                    }
                    val notice = when {
                        result == SwitchResult.Retrying -> Notice.Retrying
                        on || unconfirmedBefore -> Notice.LostControl
                        // No timer is there to help.
                        else -> Notice.Unfinished
                    }
                    current.update { it.copy(checking = false, held = null, notice = notice, showCallWarning = true) }
                    lookAgainLater()
                }
                SwitchResult.NeedsPermission, SwitchResult.NeedsSetup, SwitchResult.Unreadable, SwitchResult.InCall, SwitchResult.ScreenFailed -> {
                    store.setUnconfirmed(slot, unconfirmedBefore)
                    store.setMayBeOn(slot, mayBeOnBefore)
                    current.update {
                        it.copy(
                            checking = false,
                            notice = when (result) {
                                SwitchResult.NeedsPermission -> Notice.NeedsPermission
                                SwitchResult.NeedsSetup -> Notice.NeedsSetup
                                SwitchResult.InCall -> Notice.InCall
                                SwitchResult.ScreenFailed -> Notice.ScreenFailed
                                else -> Notice.Unreadable
                            },
                            showCallWarning = it.held ?: mayBeOnBefore,
                        )
                    }
                }
            }
        }
    }

    /** Records how a change ended. [held] is null when only the person can tell, and they said it's off. */
    private suspend fun settle(slot: Int, held: Boolean?, notice: Notice?) {
        store.setUnconfirmed(slot, false)
        store.setMayBeOn(slot, held == true)
        current.update { it.copy(checking = false, held = held, notice = notice, showCallWarning = held == true) }
    }

    /** Reads the SIMs and mode again. A running switch reports its own result, and goes through other modes on its way. */
    private fun look() {
        if (switching?.isActive == true) return
        looking?.cancel()
        looking = viewModelScope.launch {
            val needsPermission = !phone.canRead()
            val sims = phone.sims()
            // Not saved, because a SIM can be gone for a moment.
            val wanted = store.slot() ?: phone.dataSlot()
            val slot = if (sims.isEmpty() || sims.any { it.slot == wanted }) wanted else sims.first().slot
            current.update { it.copy(needsPhonePermission = needsPermission, sims = sims, slot = slot) }

            // Without phone access, the SIM's slot is only a guess.
            val canAsk = !needsPermission && current.value.route == Route.OneTap
            val alsoOn = sims.find { it.slot != slot && (if (canAsk) phone.isFiveGOnly(it.slot) else null) ?: store.mayBeOn(it.slot) }
            val reported = if (canAsk) phone.isFiveGOnly(slot) else null
            val unfinished = store.unconfirmed(slot)
            val unconfirmed = reported != null && unfinished
            val timerRuns = unconfirmed && phone.willSwitchBack(slot) != false
            // Until the timer is done, the phone may report a mode its modem hasn't accepted.
            val held = if (timerRuns) true else reported
            val blocked = canAsk && phone.is5gBlocked(slot) == true
            val calls = if (canAsk) phone.callsOver5g(slot) else null
            var notice = current.value.notice
            if (notice == Notice.Confirmed && held != true) notice = null
            if (held != null && (notice == Notice.ConfirmAutomatic || notice == Notice.Confirm5gOnly)) notice = null
            if (held != null && notice == Notice.Unfinished) notice = null
            if (unfinished && !canAsk && notice == null && !toldUnfinished) {
                toldUnfinished = true
                notice = Notice.Unfinished
            }
            if (blocked && notice == Notice.Allowed5g || !blocked && notice == Notice.StillBlocked) notice = null
            if (timerRuns) {
                lookAgainLater()
            } else if (unconfirmed) {
                store.setUnconfirmed(slot, false)
                notice = when {
                    notice == Notice.Retrying -> null
                    held == false -> Notice.SwitchUndone
                    notice == Notice.LostControl -> null
                    else -> notice
                }
            }
            if (held != null) store.setMayBeOn(slot, held)
            val warn = held ?: store.mayBeOn(slot)
            current.update { it.copy(alsoOn = alsoOn, held = held, blocked5g = blocked, callsOver5g = calls, notice = notice, showCallWarning = warn) }
        }
    }

    private fun lookAgainLater() {
        lookingAgain?.cancel()
        lookingAgain = viewModelScope.launch {
            delay(USUALLY_UNDONE_AFTER)
            look()
        }
    }

    private fun openHiddenScreen(purpose: ModeChoice) {
        // The phone would refuse, and its screen would show the new choice all the same.
        if (phone.isInCall()) {
            current.update { it.copy(notice = Notice.InCall) }
            return
        }
        if (!phone.openHiddenScreen()) {
            current.update { it.copy(notice = Notice.NoHiddenScreen) }
            return
        }
        // Only the person knows what they chose there, so ask. Until they answer, warn as if 5G only is on.
        if (purpose == ModeChoice.Automatic) {
            current.update { it.copy(notice = Notice.ConfirmAutomatic.takeIf { _ -> it.showCallWarning }, floating = purpose) }
            return
        }
        val slot = current.value.slot
        // When it may have been on already, choosing nothing doesn't mean it's off.
        current.update { it.copy(notice = Notice.Confirm5gOnly.takeIf { _ -> !it.showCallWarning }, showCallWarning = true, floating = purpose) }
        viewModelScope.launch {
            store.setSlot(slot)
            store.setMayBeOn(slot, true)
        }
    }

    private fun allow5g() {
        val slot = current.value.slot
        viewModelScope.launch {
            val allowed = phone.allow5g(slot)
            current.update {
                it.copy(
                    blocked5g = it.blocked5g && allowed != true,
                    notice = when (allowed) {
                        true -> Notice.Allowed5g
                        false -> Notice.StillBlocked
                        null -> Notice.NeedsSetup
                    },
                )
            }
            // Also ends a look that read the rule before it changed.
            look()
        }
    }

    private fun setCallsOver5g(on: Boolean) {
        if (phone.isInCall()) {
            current.update { it.copy(notice = Notice.InCall) }
            return
        }
        val slot = current.value.slot
        viewModelScope.launch {
            val now = phone.setCallsOver5g(slot, on)
            current.update {
                it.copy(
                    callsOver5g = now,
                    notice = when (now) {
                        // Whatever stopped an earlier try no longer does.
                        on -> it.notice.takeIf { notice -> notice !in listOf(Notice.CallsUnchanged, Notice.InCall, Notice.NeedsSetup) }
                        null -> Notice.NeedsSetup
                        else -> Notice.CallsUnchanged
                    },
                )
            }
            // Also ends a look that read the setting before it changed.
            look()
        }
    }

    private fun pickSim(slot: Int) {
        if (current.value.checking) return
        viewModelScope.launch {
            store.setSlot(slot)
            current.update { it.copy(notice = null) }
            look()
        }
    }
}
