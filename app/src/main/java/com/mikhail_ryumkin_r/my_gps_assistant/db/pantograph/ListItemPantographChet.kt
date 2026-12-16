package com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph

import android.os.Parcel
import android.os.Parcelable
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.writeWarningRoute

class ListItemPantographChet(): Parcelable {

    var idChet: Int = 0
    var warningRoute: WarningRouteBinding? = null
    internal var importedFromDu61 = false
    var startChet: Int = 0
    var picketStartChet: Int = 0

    constructor(parcel: Parcel) : this() {
        idChet = parcel.readInt()
        warningRoute = parcel.readWarningRoute()
        startChet = parcel.readInt()
        picketStartChet = parcel.readInt()
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(idChet)
        dest.writeWarningRoute(warningRoute)
        dest.writeInt(startChet)
        dest.writeInt(picketStartChet)
    }

    companion object CREATOR : Parcelable.Creator<ListItemPantographChet> {
        override fun createFromParcel(parcel: Parcel): ListItemPantographChet {
            return ListItemPantographChet(parcel)
        }

        override fun newArray(size: Int): Array<ListItemPantographChet?> {
            return arrayOfNulls(size)
        }
    }
}
