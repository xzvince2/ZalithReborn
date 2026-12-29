package com.xvince.zenith

import android.content.Context
import com.xvince.zenith.InfoDistributor.APP_NAME

class InfoCenter {
    companion object {

        @JvmStatic
        fun replaceName(context: Context, resString: Int): String = context.getString(resString, APP_NAME)
    }
}
