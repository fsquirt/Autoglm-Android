package com.guanxiaoyu.autoglm_android

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build     // 代替 Terminal
import androidx.compose.material.icons.filled.PlayArrow // 代替 Code
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.guanxiaoyu.autoglm_android.ui.theme.AutoglmAndroidTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    // --- Shizuku 监听代码 (保持不变) ---
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d("AutoGLM", "Shizuku Binder Received!")
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.d("AutoGLM", "Shizuku Binder Dead!")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 初始化 Chaquopy Python 环境
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        checkShizukuPermission()
        enableEdgeToEdge()

        startAutoGLMService()

        setContent {
            AutoglmAndroidTheme {
                MainScreen() // 入口改成 MainScreen
            }
        }
    }

    private fun startAutoGLMService() {
        val intent = Intent(this, AutoGLMService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
    }

    private fun checkShizukuPermission() {
        try {
            if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(0)
            }
        } catch (e: Exception) {
            Log.e("AutoGLM", "Shizuku error", e)
        }
    }
}

// 定义页面枚举
enum class AppScreen {
    Home,
    Settings,
    AdbTester,
    PythonTester,
    About
}

@Composable
fun MainScreen() {
    // 1. 修改默认页面为 Home
    var currentScreen by remember { mutableStateOf(AppScreen.Home) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    icon = { Icon(androidx.compose.material.icons.Icons.Filled.Home, contentDescription = "Home") },
                    label = { Text("主页") },
                    selected = currentScreen == AppScreen.Home,
                    onClick = { currentScreen = AppScreen.Home }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Filled.Settings, "设置") },
                    label = { Text("配置") },
                    selected = currentScreen == AppScreen.Settings,
                    onClick = { currentScreen = AppScreen.Settings }
                )
                NavigationBarItem(
                    icon = { Icon(androidx.compose.material.icons.Icons.Filled.Build, contentDescription = "ADB") },
                    label = { Text("ADB") },
                    selected = currentScreen == AppScreen.AdbTester,
                    onClick = { currentScreen = AppScreen.AdbTester }
                )
                NavigationBarItem(
                    icon = { Icon(androidx.compose.material.icons.Icons.Filled.PlayArrow, contentDescription = "Python") },
                    label = { Text("Python") },
                    selected = currentScreen == AppScreen.PythonTester,
                    onClick = { currentScreen = AppScreen.PythonTester }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Filled.Info, "关于") }, // 需要 import androidx.compose.material.icons.filled.Info
                    label = { Text("关于") },
                    selected = currentScreen == AppScreen.About,
                    onClick = { currentScreen = AppScreen.About }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            // 3. 增加页面跳转分支
            when (currentScreen) {
                AppScreen.Home -> AutoGLMHome() // <--- 跳转新页面
                AppScreen.Settings -> SettingsScreen()
                AppScreen.AdbTester -> AdbShellTester()
                AppScreen.PythonTester -> PythonTester()
                AppScreen.About -> AboutScreen()
            }
        }
    }
}

interface PythonLogCallback {
    fun onLog(text: String)
}

@Composable
fun AutoGLMHome() {
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("回到桌面，然后打开美团帮我点一杯奶茶。") }

    // 监听日志
    val logOutput by LogManager.logs.collectAsState()
    val logScrollState = rememberScrollState()

    // 日志自动滚动
    LaunchedEffect(logOutput) {
        logScrollState.animateScrollTo(logScrollState.maxValue)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("将军!请下命令吧!", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)

        Spacer(modifier = Modifier.height(16.dp))

        // 任务输入框
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("让 AI 做什么？") },
            modifier = Modifier.fillMaxWidth().height(120.dp),
            maxLines = 5
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 按钮组
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    LogManager.clear()
                    LogManager.appendLog("正在提交任务...\n")
                    // 从 APP 启动任务，Intent 带参数
                    val intent = Intent(context, AutoGLMService::class.java).apply {
                        putExtra("prompt", prompt)
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("开始执行")
            }

            // 停止按钮
            OutlinedButton(
                onClick = {
                    val intent = Intent(context, AutoGLMService::class.java).apply {
                        action = AutoGLMService.ACTION_STOP_TASK
                    }
                    context.startService(intent)
                },
                modifier = Modifier.weight(0.5f)
            ) {
                Text("停止")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text("运行日志", style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.height(8.dp))

        // 日志显示区
        Card(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(8.dp).verticalScroll(logScrollState)) {
                Text(
                    text = logOutput,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val config = remember { ConfigManager.getConfig(context) }

    var apiUrl by remember { mutableStateOf(config.apiUrl) }
    var modelName by remember { mutableStateOf(config.modelName) }
    var apiKey by remember { mutableStateOf(config.apiKey) }

    // 两个开关的状态
    var goHomeFirst by remember { mutableStateOf(config.goHomeFirst) }
    var pressBackFirst by remember { mutableStateOf(config.pressBackFirst) }

    // 自动保存 (监听所有变量)
    LaunchedEffect(apiUrl, modelName, apiKey, goHomeFirst, pressBackFirst) {
        ConfigManager.saveConfig(context, apiUrl, modelName, apiKey, goHomeFirst, pressBackFirst)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("全局配置", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(value = apiUrl, onValueChange = { apiUrl = it }, label = { Text("API 地址") }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("模型名称") }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth())

        Spacer(modifier = Modifier.height(24.dp))
        Divider()
        Spacer(modifier = Modifier.height(16.dp))

        Text("通知启动行为 (互斥选项)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))

        // 选项 1: 先回主页
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("强制返回主页", style = MaterialTheme.typography.titleMedium)
                Text("按两次 Home 键，确保从桌面开始", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
            Switch(
                checked = goHomeFirst,
                onCheckedChange = { isChecked ->
                    goHomeFirst = isChecked
                    // 互斥逻辑：如果开启了回主页，必须关闭按返回键
                    if (isChecked) pressBackFirst = false
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 选项 2: 仅按返回键
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("收起通知栏+输入法", style = MaterialTheme.typography.titleMedium)
                Text("按两次 Back 键，保留当前前台应用", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
            Switch(
                checked = pressBackFirst,
                onCheckedChange = { isChecked ->
                    pressBackFirst = isChecked
                    // 互斥逻辑：如果开启了按返回键，必须关闭回主页
                    if (isChecked) goHomeFirst = false
                }
            )
        }
    }
}

// --- ADB 测试页面 ---
@Composable
fun AdbShellTester() {
    var commandText by remember { mutableStateOf("id") }
    var outputText by remember { mutableStateOf("等待执行 ADB 命令...") }
    var isRunning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("ADB Shell (Shizuku)", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = commandText,
            onValueChange = { commandText = it },
            label = { Text("输入命令") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = {
                isRunning = true
                scope.launch(Dispatchers.IO) {
                    val result = CommandExecutor.exec(commandText)
                    withContext(Dispatchers.Main) {
                        isRunning = false
                        outputText = result
                    }
                }
            },
            enabled = !isRunning,
            modifier = Modifier.align(androidx.compose.ui.Alignment.End)
        ) { Text(if (isRunning) "执行中..." else "运行") }
        Spacer(modifier = Modifier.height(10.dp))
        Divider()
        Box(modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(top = 10.dp)) {
            Text(outputText)
        }
    }
}

// ---  Python 测试页面 ---
@Composable
fun PythonTester() {
    var outputLog by remember { mutableStateOf("点击下方按钮测试 Python 环境...") }
    var isRunning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Python 环境测试", style = MaterialTheme.typography.headlineSmall)
        Text("测试文件: src/main/python/test.py", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)

        Spacer(modifier = Modifier.height(16.dp))

        // 显示日志的区域
        Card(
            modifier = Modifier
                .weight(1f) // 占据剩余大部分空间
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .verticalScroll(scrollState)
            ) {
                Text(
                    text = outputLog,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace // 等宽字体看起来像控制台
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                isRunning = true
                outputLog = "正在运行 Python 脚本...\n请稍候..."

                scope.launch(Dispatchers.IO) {
                    val result = try {
                        val py = Python.getInstance()
                        // 获取 test.py 模块
                        val module = py.getModule("test")
                        // 调用 run_import_test 函数，并获取返回值
                        module.callAttr("run_import_test").toString()
                    } catch (e: Exception) {
                        "Java 层调用错误:\n${e.message}\n请检查 test.py 是否存在或语法错误。"
                    }

                    withContext(Dispatchers.Main) {
                        isRunning = false
                        outputLog = result
                    }
                }
            },
            enabled = !isRunning,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isRunning) "运行中..." else "运行 test.py 测试引入")
        }
    }
}

@Composable
fun AboutScreen() {
    // 用于打开浏览器链接
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()), // 防止屏幕小的时候显示不全
        horizontalAlignment = Alignment.CenterHorizontally, // 【关键】所有内容水平居中
        verticalArrangement = Arrangement.Center // 垂直居中
    ) {
        // 1. 标题 (大字体)
        Text(
            text = "Autoglm-Android",
            style = MaterialTheme.typography.displaySmall, // 使用大号字体
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 2. 作者
        Text(
            text = "Author: 关小雨",
            style = MaterialTheme.typography.bodyLarge
        )

        // 3. GitHub 链接 (可点击)
        Text(
            text = "https://github.com/fsquirt",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.clickable {
                uriHandler.openUri("https://github.com/fsquirt")
            }
        )

        Spacer(modifier = Modifier.height(32.dp)) // 空两行左右的高度

        // 4. 致谢
        Text(
            text = "本项目基于",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = "https://github.com/zai-org/Open-AutoGLM",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.clickable {
                uriHandler.openUri("https://github.com/zai-org/Open-AutoGLM")
            }
        )

        Spacer(modifier = Modifier.height(32.dp)) // 空两行

        // 5. 头像
        // 请确保 res/drawable/ 下有一张叫 avatar 的图片
        // 如果没有，先把下面这行改成 R.drawable.ic_launcher_foreground 测试
        Image(
            painter = painterResource(id = R.drawable.avatar),
            contentDescription = "Avatar",
            modifier = Modifier
                .size(120.dp) // 头像大小
                .clip(CircleShape) // 裁剪成圆形 (可选，看起来更好看)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 版本号 (可选)
        Text(
            text = "Version 1.0.0",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, apiLevel = 36)
@Composable
fun AppPreview() {
    AutoglmAndroidTheme {
        MainScreen()
    }
}