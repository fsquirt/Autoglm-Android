import sys
import io
import traceback

def run_import_test():
    # 1. 创建一个“内存里的文本文件”来捕获 print 的输出
    output_capture = io.StringIO()
    # 保存原来的 stdout (控制台输出)
    original_stdout = sys.stdout
    # 重定向 stdout 到我们的变量
    sys.stdout = output_capture

    try:
        print(">>> 开始测试 Python 环境...")
        print("\n1. 尝试导入 Open-AutoGLM 包...")

        # --- 这里是你的测试代码 ---
        from phone_agent import PhoneAgent
        print("   Success: import PhoneAgent")

        from phone_agent.model import ModelConfig
        print("   Success: import ModelConfig")

        from phone_agent.agent import AgentConfig
        print("   Success: import AgentConfig")
        # ------------------------

        print("\n>>> 所有包引入成功！环境正常。")


    except ImportError as e:
        print(f"\n[!] 导入失败: {e}")
        print("可能原因：pip 安装失败，或者包名不对，或者缺少 C++ 运行库。")
    except Exception as e:
        print(f"\n[!] 发生未知错误: {e}")
        traceback.print_exc() # 打印完整堆栈
    finally:
        # 恢复 stdout，否则以后 print 都看不到了
        sys.stdout = original_stdout

    # 返回捕获到的所有字符串
    return output_capture.getvalue()