package fx.stay5g.app

import android.app.Application
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import fx.stay5g.app.home.HomeViewModel
import fx.stay5g.app.speed.SpeedViewModel
import fx.stay5g.app.speed.mobileTraffic

/**
 * Builds the few things the app needs.
 *
 * It also owns the Home ViewModel. A check that is still running outlives the screen, its result is there when the
 * screen comes back, and the Quick Settings tile can't disagree with the app.
 */
open class StayApplication : Application() {
    val store by lazy {
        Store(PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) { preferencesDataStoreFile("stay5g") })
    }
    open val phone: Phone by lazy { RealPhone(this, store) }
    val speed by lazy { SpeedViewModel(phone, store, ::mobileTraffic) }
    val home by lazy { HomeViewModel(phone, store) }
}
