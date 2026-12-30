package fx.stay5g.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import fx.stay5g.app.speed.Side
import fx.stay5g.app.speed.Speed
import fx.stay5g.network.NetworkTypes
import fx.stay5g.network.RestoreStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Everything the app remembers. It stays on the phone. */
class Store(private val data: DataStore<Preferences>) : RestoreStore {
    override suspend fun load(slot: Int) = read(goBackTo(slot))?.let(::NetworkTypes)
    override suspend fun save(slot: Int, types: NetworkTypes) = write { it[goBackTo(slot)] = types.mask }

    /** The SIM to switch. Null until the person picked or switched one. */
    suspend fun slot(): Int? = read(SLOT)
    suspend fun setSlot(slot: Int) = write { it[SLOT] = slot }

    /** Whether a switch to 5G only was started but never confirmed. */
    suspend fun unconfirmed(slot: Int): Boolean = read(unconfirmedKey(slot)) ?: false
    suspend fun setUnconfirmed(slot: Int, on: Boolean) = write { it[unconfirmedKey(slot)] = on }

    /** Whether 5G only was the last thing asked for, for when the phone's mode can't be read. */
    suspend fun mayBeOn(slot: Int): Boolean = read(mayBeOnKey(slot)) ?: false
    suspend fun setMayBeOn(slot: Int, on: Boolean) = write { it[mayBeOnKey(slot)] = on }

    /** Every SIM that is, or may be, on 5G only. */
    val mayBeOnSlots: Flow<Set<Int>> = data.data
        .map { all -> SLOTS.filter { all[mayBeOnKey(it)] == true }.toSet() }
        .distinctUntilChanged()

    /** Whether the server ever ran here, so the app was set up to switch by itself. */
    val serverWasReady: Flow<Boolean> = data.data.map { it[SERVER_WAS_READY] == true }.distinctUntilChanged()
    suspend fun setServerWasReady() = write { it[SERVER_WAS_READY] = true }

    suspend fun speed(slot: Int, side: Side): Speed? = read(speedKey(slot, side, "down"))?.let {
        Speed(it, read(speedKey(slot, side, "up")) ?: 0)
    }
    suspend fun setSpeed(slot: Int, side: Side, speed: Speed) = write {
        it[speedKey(slot, side, "down")] = speed.down
        it[speedKey(slot, side, "up")] = speed.up
    }
    suspend fun clearSpeeds(slot: Int) = write {
        for (side in Side.entries) for (way in listOf("down", "up")) it.remove(speedKey(slot, side, way))
    }

    private suspend fun <T> read(key: Preferences.Key<T>): T? = data.data.first()[key]
    private suspend fun write(change: (MutablePreferences) -> Unit) { data.edit { change(it) } }

    private companion object {
        /** No phone has more. */
        val SLOTS = 0..3
        val SLOT = intPreferencesKey("slot")
        val SERVER_WAS_READY = booleanPreferencesKey("server_was_ready")
        fun goBackTo(slot: Int) = longPreferencesKey("go_back_to_$slot")
        fun unconfirmedKey(slot: Int) = booleanPreferencesKey("unconfirmed_$slot")
        fun speedKey(slot: Int, side: Side, way: String) = longPreferencesKey("speed_${slot}_${side}_$way")
        fun mayBeOnKey(slot: Int) = booleanPreferencesKey("may_be_on_$slot")
    }
}
