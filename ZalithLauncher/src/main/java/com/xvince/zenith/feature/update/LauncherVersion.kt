package com.xvince.zenith.feature.update

/** A GitHub release that is newer than the installed build */
data class LauncherVersion(
    val versionName: String,
    val notes: String,
    val publishedAt: String,
    val downloadUrl: String,
    val fileSize: Long,
    val isPreRelease: Boolean,
    /** Patch from the installed version to this one, much smaller than the APK */
    val patchUrl: String? = null,
    val patchSize: Long = 0
)
