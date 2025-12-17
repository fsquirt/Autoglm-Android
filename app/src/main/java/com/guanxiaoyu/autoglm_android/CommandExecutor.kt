package com.guanxiaoyu.autoglm_android

import android.util.Log
import rikka.shizuku.Shizuku

object CommandExecutor {
    // command 例子: "input tap 100 200" (注意：不需要 "adb shell" 前缀)
    @JvmStatic
    fun exec(command: String): String {
        if (!Shizuku.pingBinder()) {
            return "Error: Shizuku 服务未连接。\n请确保：\n1. 已安装并启动 Shizuku App\n2. Shizuku 显示“正在运行”"
        }

        // 2. 检查权限 (加了 try-catch 防止闪退)
        if (!checkPermission()) {
            // 如果没权限，这里再尝试请求一次，但通常需要在 UI 线程处理结果
            // 这里返回错误信息提示用户去授权
            return "Error: 没有 Shizuku 权限。\n请去 Shizuku App -> 管理已授权应用 -> 找到本应用并开启。"
        }

        return try {
            // 通过 Shizuku 创建一个进程执行命令
            val process = Shizuku.newProcess(arrayOf("sh", "-c", command), null, null)

            // 读取输出 (stdout)
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val error = process.errorStream.bufferedReader().use { it.readText() }

            process.waitFor()

            if (error.isNotEmpty()) {
                Log.e("AutoGLM", "Error: $error")
                return output + "\nError: " + error
            }
            output
        } catch (e: Exception) {
            e.printStackTrace()
            "Exception: ${e.message}"
        }
    }

    private fun checkPermission(): Boolean {
        try {
            // 【修改】这里加上 try-catch，因为即使 pingBinder 返回 true，
            // 极少数情况下 checkSelfPermission 依然可能抛异常
            if (Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return true
            } else {
                if (Shizuku.shouldShowRequestPermissionRationale()) {
                    return false
                } else {
                    // 尝试请求权限 (注意：这只是发送请求，不会阻塞等待结果)
                    Shizuku.requestPermission(0)
                    return false
                }
            }
        } catch (e: Throwable) {
            // 捕获所有异常（包括 IllegalStateException），视为无权限，防止闪退
            Log.e("AutoGLM", "Check permission failed", e)
            return false
        }
    }

}