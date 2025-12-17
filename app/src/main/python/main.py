import sys
import os
import traceback
from java.lang import System # 用于简单的 Java 交互

# 引入你的猴子补丁
import adb_adapter

# 引入 AutoGLM 核心库
from phone_agent import PhoneAgent
from phone_agent.agent import AgentConfig
from phone_agent.model import ModelConfig

class AndroidStdout:
    """
    重定向 Python 的 stdout/stderr 到 Android 的 UI 回调接口
    """
    def __init__(self, callback):
        self.callback = callback

    def write(self, text):
        # 调用 Java 的 onLog 方法
        # text 可能是一小段，也可能是换行符
        if text:
            self.callback.onLog(text)

    def flush(self):
        pass

def run_task(base_url, model_name, api_key, prompt, log_callback):
    """
    给 Android 调用的主入口函数
    """
    # 1. 重定向标准输出到 UI
    original_stdout = sys.stdout
    original_stderr = sys.stderr

    # 创建重定向器
    redirector = AndroidStdout(log_callback)
    sys.stdout = redirector
    sys.stderr = redirector

    try:
        print(">>> 初始化环境...")

        # 2. 激活 ADB 猴子补丁 (关键!)
        adb_adapter.apply_patch()
        print(">>> ADB Monkey Patch 已激活 (Shizuku 模式)")

        # 3. 配置参数 (直接使用对象，不用 argparse)
        print(f">>> 配置模型: {model_name}")
        print(f">>> API URL: {base_url}")

        model_config = ModelConfig(
            base_url=base_url,
            model_name=model_name,
            api_key=api_key
        )

        agent_config = AgentConfig(
            max_steps=50,      # 可以根据需要调整
            device_id=None,    # 补丁会自动处理
            verbose=True,      # 输出详细日志
            lang="cn"          # 默认中文
        )

        # 4. 初始化 Agent
        print(">>> 正在初始化 PhoneAgent...")
        agent = PhoneAgent(
            model_config=model_config,
            agent_config=agent_config,
        )

        # 5. 执行任务
        print(f"\n>>> 开始执行任务: {prompt}\n")
        print("=" * 30)

        result = agent.run(prompt)

        print("=" * 30)
        print(f"\n✅ 任务完成!\n结果: {result}")

    except Exception as e:
        print(f"\n❌ 发生错误: {e}")
        traceback.print_exc()
    finally:
        # 恢复标准输出，防止影响其他逻辑
        sys.stdout = original_stdout
        sys.stderr = original_stderr