package com.mikhail_ryumkin_r.my_gps_assistant.db.customField

import android.os.Parcel
import android.os.Parcelable
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.writeWarningRoute

class ListItemCustomFieldChet(): Parcelable {
    var idChetCustom: Int = 0
    var warningRoute: WarningRouteBinding? = null
    var startChetCustom: Int = 0
    var picketStartChetCustom: Int = 0
    var fieldChetCustom: String = ""

    constructor(parcel: Parcel) : this() {
        idChetCustom = parcel.readInt()
        warningRoute = parcel.readWarningRoute()
        startChetCustom = parcel.readInt()
        picketStartChetCustom = parcel.readInt()
        fieldChetCustom = parcel.readString().toString()
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(idChetCustom)
        dest.writeWarningRoute(warningRoute)
        dest.writeInt(startChetCustom)
        dest.writeInt(picketStartChetCustom)
        dest.writeString(fieldChetCustom)
    }

    companion object CREATOR : Parcelable.Creator<ListItemCustomFieldChet> {
        override fun createFromParcel(parcel: Parcel): ListItemCustomFieldChet? {
            return ListItemCustomFieldChet(parcel)
        }

        override fun newArray(size: Int): Array<out ListItemCustomFieldChet?>? {
            return arrayOfNulls(size)
        }

    }
}
