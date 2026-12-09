package com.leon.superisland.diagnostics

import java.io.File

/** 检查暂存 APK 的读取状态，失败时删除不完整副本。 */
object TargetApkStaging {
    fun validate(destination: File, expectedBytes: Long, successful: Boolean): Boolean =
        (successful && destination.isFile && destination.length() == expectedBytes).also { if (!it) destination.delete() }
}
