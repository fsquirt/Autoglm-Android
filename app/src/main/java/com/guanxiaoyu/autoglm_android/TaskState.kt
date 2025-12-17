package com.guanxiaoyu.autoglm_android

object TaskState {
    // @JvmStatic 让 Python 能像访问静态变量一样访问它
    @JvmStatic
    @Volatile
    var isStopped: Boolean = false

    fun reset() {
        isStopped = false
    }

    fun stop() {
        isStopped = true
    }
}