package com.guanxiaoyu.autoglm_android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.chaquo.python.Python
import kotlinx.coroutines.*

class AutoGLMService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())
    private var pythonJob: Job? = null

    companion object {
        const val CHANNEL_ID_SILENT = "autoglm_channel_silent" // 常驻通知 (静音)
        const val CHANNEL_ID_HIGH = "autoglm_channel_high_v2"     // 结果通知 (弹窗+声音)

        const val NOTIFICATION_ID_ONGOING = 1
        const val NOTIFICATION_ID_RESULT = 2

        const val KEY_TEXT_REPLY = "key_text_reply"
        const val ACTION_RUN_TASK = "com.guanxiaoyu.autoglm.RUN_TASK"
        const val ACTION_STOP_TASK = "com.guanxiaoyu.autoglm.STOP_TASK" // 新增停止动作
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        // 启动时显示空闲通知
        startForeground(NOTIFICATION_ID_ONGOING, createIdleNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_STICKY
        val action = intent.action

        // === 1. 从通知栏输入框启动 ===
        if (ACTION_RUN_TASK == action) {
            val remoteInput = RemoteInput.getResultsFromIntent(intent)
            val inputPrompt = remoteInput?.getCharSequence(KEY_TEXT_REPLY)?.toString()

            if (!inputPrompt.isNullOrBlank()) {
                val config = ConfigManager.getConfig(this)
                // 标记 isFromNotification = true
                startTask(config, inputPrompt, isFromNotification = true)
            }
        }
        // === 2. 停止当前任务 ===
        else if (ACTION_STOP_TASK == action) {
            stopTask()
        }
        // === 3. 从 APP 首页启动 ===
        else if (intent.hasExtra("prompt")) {
            // 从 APP 启动时，通常不需要先回主页，或者强制回主页，这里我们读取配置
            val config = ConfigManager.getConfig(this)
            val prompt = intent.getStringExtra("prompt") ?: ""
            // 这里假设 APP 启动的不强制回主页，或者你也想遵循配置，这里设为 false 或 true 看你需求
            // 既然你说是“通过通知输入命令是否要先回到主页”，那 APP 内启动我就传 false
            startTask(config, prompt, isFromNotification = false)
        }
        // === 4. 停止服务 ===
        else if (action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun startTask(config: ConfigManager.ConfigData, prompt: String, isFromNotification: Boolean) {
        if (pythonJob?.isActive == true) {
            LogManager.appendLog("\n⚠️ 任务正在运行中，请先停止。\n")
            return
        }

        // 【新增】重置停止标记
        TaskState.reset()
        // 更新为“运行中”通知 (带停止按钮)
        updateNotification(createRunningNotification(prompt))

        pythonJob = serviceScope.launch {
            try {
                // --- 核心逻辑：回主页 ---
                if (isFromNotification) {
                    if (config.goHomeFirst) {
                        LogManager.appendLog("\n🏠 正在返回主页...\n")
                        CommandExecutor.exec("input keyevent KEYCODE_HOME")
                        delay(300)
                        CommandExecutor.exec("input keyevent KEYCODE_HOME")
                        //delay(800) // 等动画
                    }
                    else if (config.pressBackFirst) {
                        LogManager.appendLog("\n🔙 正在关闭通知栏...\n")
                        // 模拟按2次返回键，收起输入法+通知栏
                        CommandExecutor.exec("input keyevent KEYCODE_BACK")
                        delay(800) // 等动画
                        CommandExecutor.exec("input keyevent KEYCODE_BACK")
                    }
                }

                LogManager.appendLog("\n🚀 开始执行: $prompt\n")

                val py = Python.getInstance()
                val mainModule = py.getModule("main")

                val callback = object : PythonLogCallback {
                    override fun onLog(text: String) {
                        LogManager.appendLog(text)
                    }
                }

                // 阻塞执行 Python
                mainModule.callAttr("run_task", config.apiUrl, config.modelName, config.apiKey, prompt, callback)

                // --- 任务成功完成 ---
                LogManager.appendLog("\n🏁 任务完成。\n")
                showCompletionNotification("任务执行完成", "点击查看详细日志")

            } catch (e: Exception) {
                // 如果是我们在 Python 里抛出的 InterruptedError，这里会捕获到
                if (e.message?.contains("Task stopped") == true) {
                    LogManager.appendLog("\n🛑 任务已成功终止。\n")
                } else {
                    LogManager.appendLog("\n❌ 异常: ${e.message}\n")
                    e.printStackTrace()
                    showCompletionNotification("任务出错", "请查看日志") // 出错也弹个窗
                }
            } finally {
                // 恢复为空闲通知
                updateNotification(createIdleNotification())
            }
        }
    }

    private fun stopTask() {
        // 设置停止标记，Python 下一次调 ADB 时就会炸
        TaskState.stop()

        if (pythonJob?.isActive == true) {
            pythonJob?.cancel() // 取消协程
            LogManager.appendLog("\n🛑 正在停止任务...\n")
            // 通知 UI 会在 finally 块里恢复
        }
    }

    // --- 通知构建区 ---
    private fun updateNotification(notification: Notification) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID_ONGOING, notification)
    }

    // 1. 结果弹窗通知 (High Priority)
    private fun showCompletionNotification(title: String, text: String) {
        val contentIntent = Intent(this, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(this, 0, contentIntent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_HIGH)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            // 必须设置 Priority 为 MAX 或 HIGH
            .setPriority(NotificationCompat.PRIORITY_MAX)
            // 设置震动和声音默认值，确保弹出来
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            // 有些国产ROM需要这个才能横幅弹出
            .setFullScreenIntent(contentPendingIntent, true)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID_RESULT, notification)
    }

    // 2. 空闲常驻通知 (带输入框)
    private fun createIdleNotification(): Notification {
        val contentIntent = Intent(this, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(this, 0, contentIntent, PendingIntent.FLAG_IMMUTABLE)

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY).setLabel("输入指令...").build()
        val replyIntent = Intent(this, AutoGLMService::class.java).apply { action = ACTION_RUN_TASK }
        val replyPendingIntent = PendingIntent.getService(
            this, 0, replyIntent,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_UPDATE_CURRENT
        )

        val action = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "执行", replyPendingIntent)
            .addRemoteInput(remoteInput).build()

        return NotificationCompat.Builder(this, CHANNEL_ID_SILENT)
            .setContentTitle("AutoGLM 助手 (空闲)")
            .setContentText("在此输入指令，或点击进入 APP")
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentIntent(contentPendingIntent)
            .addAction(action)
            .setOngoing(true)
            .build()
    }

    // 3. 运行中常驻通知 (带停止按钮)
    private fun createRunningNotification(currentTask: String): Notification {
        val contentIntent = Intent(this, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(this, 0, contentIntent, PendingIntent.FLAG_IMMUTABLE)

        // 停止按钮
        val stopIntent = Intent(this, AutoGLMService::class.java).apply { action = ACTION_STOP_TASK }
        val stopPendingIntent = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE)
        val stopAction = NotificationCompat.Action.Builder(android.R.drawable.ic_delete, "停止任务", stopPendingIntent).build()

        return NotificationCompat.Builder(this, CHANNEL_ID_SILENT)
            .setContentTitle("AutoGLM 正在运行...")
            .setContentText(currentTask)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentIntent(contentPendingIntent)
            .setProgress(0, 0, true)
            .addAction(stopAction) // 添加停止按钮
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 渠道 1: 静默常驻 (运行中、空闲)
            val channelSilent = NotificationChannel(CHANNEL_ID_SILENT, "AutoGLM 服务状态", NotificationManager.IMPORTANCE_LOW)
            manager.createNotificationChannel(channelSilent)

            // 渠道 2: 高优先级 (任务完成弹窗)
            val channelHigh = NotificationChannel(CHANNEL_ID_HIGH, "AutoGLM 任务通知", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                description = "任务完成或出错时的提示"
            }
            manager.createNotificationChannel(channelHigh)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        pythonJob?.cancel()
        serviceScope.cancel()
    }
}