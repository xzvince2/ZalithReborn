package com.xvince.zenith.feature.download.enums

import com.xvince.zenith.feature.download.platform.AbstractPlatformHelper
import com.xvince.zenith.feature.download.platform.curseforge.CurseForgeHelper
import com.xvince.zenith.feature.download.platform.modrinth.ModrinthHelper

enum class Platform(val pName: String, val helper: AbstractPlatformHelper) {
    MODRINTH("Modrinth", ModrinthHelper()),
    CURSEFORGE("CurseForge", CurseForgeHelper())
}