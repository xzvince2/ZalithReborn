package com.xvince.zenith.feature.download

import androidx.lifecycle.ViewModel
import com.xvince.zenith.feature.download.item.InfoItem
import com.xvince.zenith.feature.download.platform.AbstractPlatformHelper

class InfoViewModel : ViewModel() {
    var platformHelper: AbstractPlatformHelper? = null
    var infoItem: InfoItem? = null
}