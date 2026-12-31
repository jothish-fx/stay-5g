package fx.stay5g.network.selfhost

import android.os.IBinder
import android.os.Parcel
import android.os.Parcelable

/**
 * Carries a live binder through a Bundle, which has no direct way to hold one.
 *
 * Adapted from Shizuku-API's BinderContainer (MIT, © 2021 RikkaW). The server puts its shell binder in one of these and
 * hands it to the app's [ServerReceiver] through a content-provider call; the app reads the binder back out.
 */
class BinderCarrier(@JvmField val binder: IBinder?) : Parcelable {
    private constructor(source: Parcel) : this(source.readStrongBinder())

    override fun describeContents() = 0
    override fun writeToParcel(dest: Parcel, flags: Int) = dest.writeStrongBinder(binder)

    companion object {
        const val KEY = "fx.stay5g.binder"

        @JvmField
        val CREATOR = object : Parcelable.Creator<BinderCarrier> {
            override fun createFromParcel(source: Parcel) = BinderCarrier(source)
            override fun newArray(size: Int) = arrayOfNulls<BinderCarrier>(size)
        }
    }
}
