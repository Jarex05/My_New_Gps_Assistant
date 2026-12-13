package com.mikhail_ryumkin_r.my_gps_assistant.db.brake

import android.os.Parcel
import android.os.Parcelable
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.writeWarningRoute

class ListItemBrakeChet(): Parcelable {
    var idChet: Int = 0
    var warningRoute: WarningRouteBinding? = null
    var startChet: Int = 0
    var picketStartChet: Int = 0
    var fieldChetCustom: String = ""

    constructor(parcel: Parcel) : this() {
        idChet = parcel.readInt()
        warningRoute = parcel.readWarningRoute()
        startChet = parcel.readInt()
        picketStartChet = parcel.readInt()
        fieldChetCustom = parcel.readString().toString()
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(idChet)
        dest.writeWarningRoute(warningRoute)
        dest.writeInt(startChet)
        dest.writeInt(picketStartChet)
        dest.writeString(fieldChetCustom)
    }

    companion object CREATOR : Parcelable.Creator<ListItemBrakeChet> {
        override fun createFromParcel(parcel: Parcel): ListItemBrakeChet {
            return ListItemBrakeChet(parcel)
        }

        override fun newArray(size: Int): Array<ListItemBrakeChet?> {
            return arrayOfNulls(size)
        }
    }
}