package fx.stay5g.app.about

import android.content.Context
import android.content.Intent
import android.os.Build
import fx.stay5g.app.home.HomeState
import fx.stay5g.app.home.Route

/** Always in English, because it is for the project's issue form. SIM names stay out: people put anything in there. */
internal fun phoneReport(state: HomeState, maker: String, model: String, android: String, oneUi: String?, app: String) = """
    Phone: $maker $model
    Android: $android${oneUi?.let { ", One UI $it" }.orEmpty()}
    Stay 5G: $app
    Carrier and country: 
    What worked (one tap, hidden screen, both, neither): 
    One tap ready: ${state.route.words()}
    Connection: ${state.connection}
    5G only: ${state.held.words()}
    Calls over 5G: ${state.callsOver5g.words()}
""".trimIndent()

private fun Route.words() = when (this) {
    Route.OneTap -> "with Shizuku"
    Route.Helper -> "with the tap helper"
    Route.HiddenScreen -> "no"
}

private fun Boolean?.words() = when (this) {
    true -> "on"
    false -> "off"
    null -> "unknown"
}

/** Samsung counts from 90000: 150100 is One UI 6.1. */
internal fun oneUi(number: Int?): String? =
    number?.minus(90_000)?.takeIf { it > 0 }?.let { "${it / 10_000}.${it % 10_000 / 100}" }

private fun samsungsNumber(): Int? = try {
    Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null)
} catch (_: ReflectiveOperationException) {
    null
}

fun Context.sharePhoneReport(state: HomeState, app: String) {
    val report = phoneReport(state, Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, oneUi(samsungsNumber()), app)
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), null))
}
