package com.mikhail_ryumkin_r.my_gps_assistant.db.customField

import android.os.Parcel
import android.os.Parcelable
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.writeWarningRoute

class ListItemCustomFieldNechet(): Parcelable {
    var idNechetCustom: Int = 0
    var warningRoute: WarningRouteBinding? = null
    var startNechetCustom: Int = 0
    var picketStartNechetCustom: Int = 0
    var fieldNechetCustom: String = ""

    constructor(parcel: Parcel) : this() {
        idNechetCustom = parcel.readInt()
        warningRoute = parcel.readWarningRoute()
        startNechetCustom = parcel.readInt()
        picketStartNechetCustom = parcel.readInt()
        fieldNechetCustom = parcel.readString().toString()
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(idNechetCustom)
        dest.writeWarningRoute(warningRoute)
        dest.writeInt(startNechetCustom)
        dest.writeInt(picketStartNechetCustom)
        dest.writeString(fieldNechetCustom)
    }

    companion object CREATOR : Parcelable.Creator<ListItemCustomFieldNechet> {
        override fun createFromParcel(parcel: Parcel): ListItemCustomFieldNechet {
            return ListItemCustomFieldNechet(parcel)
        }

        override fun newArray(size: Int): Array<ListItemCustomFieldNechet?> {
            return arrayOfNulls(size)
        }

    }
}
