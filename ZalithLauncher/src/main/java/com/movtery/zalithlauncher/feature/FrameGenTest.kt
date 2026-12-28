package com.movtery.zalithlauncher.feature

object FrameGenTest {
    /** Blocking. Writes a plain text report to [reportPath], ending with "DONE" unless it crashed. */
    external fun run(dllPath: String, reportPath: String)

    fun load() = System.loadLibrary("framegen_test")
}
