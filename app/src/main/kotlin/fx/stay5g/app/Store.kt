package fx.stay5g.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import fx.stay5g.network.NetworkTypes
import fx.stay5g.network.RestoreStore
import kotlinx.coroutines.flow.first

/** Everything the app remembers. It stays on the phone. */
class Store(private val data: DataStore<Preferences>) : RestoreStore {
    override suspend fun load(slot: Int) = read(goBackTo(slot))?.let(::NetworkTypes)
    override suspend fun save(slot: Int, types: NetworkTypes) = write { it[goBackTo(slot)] = types.mask }

    suspend fun slot(): Int = read(SLOT) ?: 0
    suspend fun setSlot(slot: Int) = write { it[SLOT] = slot }

    /** The slot of a switch to 5G only that was started but never confirmed. */
    suspend fun unconfirmed(): Int? = read(UNCONFIRMED)
    suspend fun setUnconfirmed(slot: Int?) = write { if (slot == null) it.remove(UNCONFIRMED) else it[UNCONFIRMED] = slot }

    /** Whether 5G only was the last thing asked for, for when the phone's mode can't be read. */
    suspend fun mayBeOn(slot: Int): Boolean = read(mayBeOnKey(slot)) ?: false
    suspend fun setMayBeOn(slot: Int, on: Boolean) = write { it[mayBeOnKey(slot)] = on }

    private suspend fun <T> read(key: Preferences.Key<T>): T? = data.data.first()[key]
    private suspend fun write(change: (MutablePreferences) -> Unit) { data.edit { change(it) } }

    private companion object {
        val SLOT = intPreferencesKey("slot")
        val UNCONFIRMED = intPreferencesKey("unconfirmed")
        fun goBackTo(slot: Int) = longPreferencesKey("go_back_to_$slot")
        fun mayBeOnKey(slot: Int) = booleanPreferencesKey("may_be_on_$slot")
    }
}
