package fx.stay5g.app

import android.app.Application
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * Builds the few things the app needs.
 *
 * It also owns the Home ViewModel, so a check that is still running outlives the screen, and its result is there when
 * the screen comes back.
 */
class StayApplication : Application(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()

    val store by lazy {
        Store(PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) { preferencesDataStoreFile("stay5g") })
    }
    val phone: Phone by lazy { RealPhone(this, store) }
}
