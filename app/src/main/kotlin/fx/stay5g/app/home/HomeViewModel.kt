package fx.stay5g.app.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fx.stay5g.app.Phone
import fx.stay5g.app.Store
import fx.stay5g.app.UNDONE_AFTER
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.SwitchResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val phone: Phone, private val store: Store) : ViewModel() {
    private val current = MutableStateFlow(HomeState())
    private var looking: Job? = null
    private var lookingAgain: Job? = null

    /** The connection is only watched while the screen is showing, and read afresh each time it comes back. */
    val state: StateFlow<HomeState> = current
        .map { it.slot to it.needsPhonePermission }
        .distinctUntilChanged()
        .flatMapLatest { (slot) -> phone.connection(slot) }
        .combine(current) { connection, state -> state.copy(connection = connection) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), HomeState())

    init {
        viewModelScope.launch {
            phone.shizuku.collect { shizuku ->
                current.update { it.copy(route = if (shizuku == ShizukuState.Ready) Route.OneTap else Route.HiddenScreen) }
                look()
            }
        }
    }

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.StayOn5g -> switch(on = true)
            HomeAction.Automatic -> switch(on = false)
            HomeAction.Allow5g -> allow5g()
            is HomeAction.OpenHiddenScreen -> openHiddenScreen(action.purpose)
            HomeAction.Returned -> {
                phone.refreshShizuku()
                look()
            }
            is HomeAction.PickSim -> pickSim(action.slot)
            HomeAction.PermissionResult -> {
                current.update { it.copy(notice = it.notice.takeIf { notice -> notice != Notice.NeedsPermission }) }
                look()
            }
            HomeAction.DismissNotice -> current.update { it.copy(notice = null) }
        }
    }

    private fun switch(on: Boolean) {
        looking?.cancel()
        lookingAgain?.cancel()
        val slot = current.value.slot
        current.update { it.copy(checking = on, notice = null, showCallWarning = on || it.showCallWarning) }
        viewModelScope.launch {
            val unconfirmedBefore = store.unconfirmed()
            val mayBeOnBefore = store.mayBeOn(slot)
            if (on) {
                // Saved first, so the next start can explain what happened if the app dies during the check.
                store.setUnconfirmed(slot)
                store.setMayBeOn(slot, true)
            }
            var result = if (on) phone.stayOn5g(slot) else phone.automatic(slot)
            // An earlier check was cut short, so its timer may still have to undo it.
            if ((result == SwitchResult.NeedsSetup || result == SwitchResult.InCall) && unconfirmedBefore == slot) result = SwitchResult.LostControl
            when (result) {
                SwitchResult.Cancelled -> Unit
                SwitchResult.Confirmed -> settle(slot, held = true, Notice.Confirmed)
                SwitchResult.Restored -> settle(slot, held = false, notice = null)
                SwitchResult.NoService -> settle(slot, held = false, Notice.NoService)
                SwitchResult.Refused -> settle(slot, held = false, Notice.Refused)
                SwitchResult.SwitchUndone -> settle(slot, held = false, Notice.SwitchUndone)
                // Ignoring "5G only" leaves it off. Ignoring "automatic" leaves it on.
                SwitchResult.Ignored -> settle(slot, held = !on, Notice.Ignored)
                SwitchResult.LostControl -> {
                    current.update { it.copy(checking = false, held = null, notice = Notice.LostControl, showCallWarning = true) }
                    lookAgainLater()
                }
                SwitchResult.NeedsPermission, SwitchResult.NeedsSetup, SwitchResult.Unreadable, SwitchResult.InCall -> {
                    store.setUnconfirmed(unconfirmedBefore)
                    store.setMayBeOn(slot, mayBeOnBefore)
                    current.update {
                        it.copy(
                            checking = false,
                            notice = when (result) {
                                SwitchResult.NeedsPermission -> Notice.NeedsPermission
                                SwitchResult.NeedsSetup -> Notice.NeedsSetup
                                SwitchResult.InCall -> Notice.InCall
                                else -> Notice.Unreadable
                            },
                            showCallWarning = it.held ?: mayBeOnBefore,
                        )
                    }
                }
            }
        }
    }

    /** Records a mode that is known for certain. */
    private suspend fun settle(slot: Int, held: Boolean, notice: Notice?) {
        store.setUnconfirmed(null)
        store.setMayBeOn(slot, held)
        current.update { it.copy(checking = false, held = held, notice = notice, showCallWarning = held) }
    }

    /** Reads the SIMs and mode again. A running check reports its own result, so it is left alone. */
    private fun look(timerIsOver: Boolean = false) {
        if (current.value.checking) return
        looking?.cancel()
        looking = viewModelScope.launch {
            val needsPermission = !phone.canRead()
            val sims = phone.sims()
            val saved = store.slot()
            val slot = if (sims.isEmpty() || sims.any { it.slot == saved }) saved else sims.first().slot
            if (slot != saved) store.setSlot(slot)
            current.update { it.copy(needsPhonePermission = needsPermission, sims = sims, slot = slot) }

            // Without phone access, the SIM's slot is only a guess.
            val canAsk = !needsPermission && current.value.route == Route.OneTap
            val held = if (canAsk) phone.isFiveGOnly(slot) else null
            val blocked = canAsk && phone.is5gBlocked(slot) == true
            var notice = current.value.notice
            if (held != true && notice == Notice.Confirmed) notice = null
            if (blocked && notice == Notice.Allowed5g || !blocked && notice == Notice.StillBlocked) notice = null
            if (held != null && store.unconfirmed() == slot) {
                if (!held) notice = Notice.SwitchUndone
                if (!held || timerIsOver) store.setUnconfirmed(null) else lookAgainLater()
            }
            if (held != null) store.setMayBeOn(slot, held)
            val warn = held ?: store.mayBeOn(slot)
            current.update { it.copy(held = held, blocked5g = blocked, notice = notice, showCallWarning = warn) }
        }
    }

    private fun lookAgainLater() {
        lookingAgain?.cancel()
        lookingAgain = viewModelScope.launch {
            delay(UNDONE_AFTER)
            look(timerIsOver = true)
        }
    }

    private fun openHiddenScreen(purpose: ModeChoice) {
        // The phone would refuse, and its screen would show "NR only" all the same.
        if (purpose == ModeChoice.FiveGOnly && phone.isInCall()) {
            current.update { it.copy(notice = Notice.InCall) }
            return
        }
        if (!phone.openHiddenScreen()) {
            current.update { it.copy(notice = Notice.NoHiddenScreen) }
            return
        }
        // Whether the setting was really changed there can't be known, so this goes by what was asked for.
        val on = purpose == ModeChoice.FiveGOnly
        val slot = current.value.slot
        current.update { it.copy(notice = null, showCallWarning = on) }
        viewModelScope.launch { store.setMayBeOn(slot, on) }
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

    private fun pickSim(slot: Int) {
        if (current.value.checking) return
        viewModelScope.launch {
            store.setSlot(slot)
            current.update { it.copy(notice = null) }
            look()
        }
    }
}
