package com.mikhail_ryumkin_r.my_gps_assistant.db.limitation

import android.os.Parcel
import android.os.Parcelable
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.writeWarningRoute

class ListItemLimitationsChet(): Parcelable {
    var idChet: Int = 0
    var warningRoute: WarningRouteBinding? = null
    var startChet: Int = 0
    var picketStartChet: Int = 0
    var finishChet: Int = 0
    var picketFinishChet: Int = 0
    var speedChet: Int = 0
    var switchChetAdd: Int = 0
    // # Кодекс: признак источника используется для подписи в списке.
    var importSource: String? = null

    constructor(parcel: Parcel) : this() {
        idChet = parcel.readInt()
        warningRoute = parcel.readWarningRoute()
        startChet = parcel.readInt()
        picketStartChet = parcel.readInt()
        finishChet = parcel.readInt()
        picketFinishChet = parcel.readInt()
        speedChet = parcel.readInt()
        switchChetAdd = parcel.readInt()
        importSource = parcel.readString()
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(idChet)
        dest.writeWarningRoute(warningRoute)
        dest.writeInt(startChet)
        dest.writeInt(picketStartChet)
        dest.writeInt(finishChet)
        dest.writeInt(picketFinishChet)
        dest.writeInt(speedChet)
        dest.writeInt(switchChetAdd)
        dest.writeString(importSource)
    }

    companion object CREATOR : Parcelable.Creator<ListItemLimitationsChet> {
        override fun createFromParcel(parcel: Parcel): ListItemLimitationsChet {
            return ListItemLimitationsChet(parcel)
        }

        override fun newArray(size: Int): Array<ListItemLimitationsChet?> {
            return arrayOfNulls(size)
        }
    }
}