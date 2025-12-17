package com.guanxiaoyu.autoglm_android

import android.content.Context

object ConfigManager {
    private const val PREF_NAME = "autoglm_config"

    // 保存配置
    fun saveConfig(
        context: Context,
        apiUrl: String,
        modelName: String,
        apiKey: String,
        goHomeFirst: Boolean,
        pressBackFirst: Boolean
    ) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().apply {
            putString("apiUrl", apiUrl)
            putString("modelName", modelName)
            putString("apiKey", apiKey)
            putBoolean("goHomeFirst", goHomeFirst)
            putBoolean("pressBackFirst", pressBackFirst)
            apply()
        }
    }

    // 获取配置 (返回一个数据类或者元组，这里用 Data Class 更清晰，不过为了兼容旧代码用元组也可以)
    // 顺序: apiUrl, modelName, apiKey, goHomeFirst
    fun getConfig(context: Context): ConfigData {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return ConfigData(
            apiUrl = prefs.getString("apiUrl", "https://open.bigmodel.cn/api/paas/v4") ?: "",
            modelName = prefs.getString("modelName", "autoglm-phone") ?: "",
            apiKey = prefs.getString("apiKey", "这里填写你自己的API密钥") ?: "",
            goHomeFirst = prefs.getBoolean("goHomeFirst", false) ,
            pressBackFirst = prefs.getBoolean("pressBackFirst", true)
        )
    }

    data class ConfigData(
        val apiUrl: String,
        val modelName: String,
        val apiKey: String,
        val goHomeFirst: Boolean,
        val pressBackFirst: Boolean
    )
}