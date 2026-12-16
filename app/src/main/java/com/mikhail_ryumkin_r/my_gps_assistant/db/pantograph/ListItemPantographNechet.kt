package com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph

import android.os.Parcel
import android.os.Parcelable
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.writeWarningRoute

class ListItemPantographNechet(): Parcelable {

    var idNechet: Int = 0
    var warningRoute: WarningRouteBinding? = null
    internal var importedFromDu61 = false
    var startNechet: Int = 0
    var picketStartNechet: Int = 0

    constructor(parcel: Parcel) : this() {
        idNechet = parcel.readInt()
        warningRoute = parcel.readWarningRoute()
        startNechet = parcel.readInt()
        picketStartNechet = parcel.readInt()
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(idNechet)
        dest.writeWarningRoute(warningRoute)
        dest.writeInt(startNechet)
        dest.writeInt(picketStartNechet)
    }

    companion object CREATOR : Parcelable.Creator<ListItemPantographNechet> {
        override fun createFromParcel(parcel: Parcel): ListItemPantographNechet {
            return ListItemPantographNechet(parcel)
        }

        override fun newArray(size: Int): Array<ListItemPantographNechet?> {
            return arrayOfNulls(size)
        }
    }
}
