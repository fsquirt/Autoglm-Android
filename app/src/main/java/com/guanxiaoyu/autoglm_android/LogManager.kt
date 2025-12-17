package com.guanxiaoyu.autoglm_android

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 单例对象：负责连接 Service (生产者) 和 Activity (消费者)
 */
object LogManager {
    // 使用 StateFlow 来存储日志，方便 Compose 监听
    private val _logs = MutableStateFlow("准备就绪。\n")
    val logs: StateFlow<String> = _logs.asStateFlow()

    // Service 调用这个方法写日志
    fun appendLog(text: String) {
        // 简单的追加逻辑，实际项目可能需要限制长度防止内存溢出
        _logs.value = _logs.value + text
    }

    // 清空日志
    fun clear() {
        _logs.value = ""
    }
}