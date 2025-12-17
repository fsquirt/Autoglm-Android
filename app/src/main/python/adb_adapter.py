import subprocess
import base64
import shlex
import os
from com.guanxiaoyu.autoglm_android import CommandExecutor
from com.guanxiaoyu.autoglm_android import TaskState

# 保存原生的 run 方法，以防万一需要调用系统命令（非 adb）
_original_run = subprocess.run

class CompletedProcess:
    """伪造的 subprocess 返回对象"""
    def __init__(self, args, returncode, stdout="", stderr=""):
        self.args = args
        self.returncode = returncode
        self.stdout = stdout
        self.stderr = stderr

def _run_shizuku_command(cmd_str):
    """调用 Kotlin 的 CommandExecutor"""
    try:
        # Kotlin 返回的是 stdout + error message，这里简单处理
        # 建议优化 Kotlin 端逻辑，或者在这里根据关键字判断错误
        result = CommandExecutor.exec(cmd_str)
        if result.startswith("Error:") or "Exception:" in result:
            return CompletedProcess(cmd_str, 1, stdout="", stderr=result)
        return CompletedProcess(cmd_str, 0, stdout=result, stderr="")
    except Exception as e:
        return CompletedProcess(cmd_str, 1, stdout="", stderr=str(e))

def adb_proxy_run(args, **kwargs):
    """
    猴子补丁核心逻辑：拦截 ADB 命令
    """
    # 每次执行 ADB 前检查是否被用户终止
    if TaskState.isStopped():
        print(">>> [ADB_PROXY] 检测到停止信号，正在强制中断 Python 任务...")
        # 抛出一个异常，Python 脚本会崩溃并退出，从而停止运行
        raise InterruptedError("Task stopped by user via TaskState")

    # 1. 检查是否是 ADB 命令
    # args 可能是 list ["adb", "shell", ...] 也可能是 str "adb shell ..."
    cmd_list = []
    if isinstance(args, list):
        cmd_list = args
    elif isinstance(args, str):
        cmd_list = shlex.split(args)

    # 如果不是 adb 命令，放行给原版 subprocess
    if not cmd_list or cmd_list[0] != "adb":
        return _original_run(args, **kwargs)

    # --- 开始处理 ADB 命令 ---

    # 2. 清洗命令：去掉 adb, -s, device_id
    # 我们假设手机只有一个环境（本机），忽略 device_id
    clean_cmd = []
    iterator = iter(cmd_list)
    try:
        while True:
            part = next(iterator)
            if part == "adb": continue
            if part == "-s":
                next(iterator) # 跳过 ID
                continue
            clean_cmd.append(part)
    except StopIteration:
        pass

    if not clean_cmd:
        return CompletedProcess(args, 0, stdout="", stderr="")

    action = clean_cmd[0]

    # === 场景 A: adb shell ... ===
    if action == "shell":
        # 拼接剩下的部分，例如 ["input", "tap", "100", "100"] -> "input tap 100 100"
        real_shell_cmd = " ".join(clean_cmd[1:])
        print(f"[ADB_PROXY] Shell: {real_shell_cmd}")
        return _run_shizuku_command(real_shell_cmd)

    # === 场景 B: adb pull <remote> <local> ===
    # screenshot.py 会用到这个
    elif action == "pull":
        remote_path = clean_cmd[1]
        local_path = clean_cmd[2]
        print(f"[ADB_PROXY] Pull: {remote_path} -> {local_path}")

        # 魔法操作：用 cat + base64 读取文件内容
        # -w 0 防止 base64 换行 (Linux base64 参数，Android 通常支持)
        # 如果 Android 的 base64 不支持 -w 0，通常默认也不换行或者我们需要之后 replace('\n', '')
        read_cmd = f"cat {remote_path} | base64"

        # 执行 Shizuku
        res_obj = _run_shizuku_command(read_cmd)

        if res_obj.returncode == 0:
            try:
                # 获取 Base64 字符串（去掉可能的空格换行）
                b64_str = res_obj.stdout.strip().replace("\n", "").replace("\r", "")

                # 解码为二进制
                file_data = base64.b64decode(b64_str)

                # 写入本地文件 (App 私有目录)
                with open(local_path, "wb") as f:
                    f.write(file_data)

                return CompletedProcess(args, 0, stdout=f"Pulled {len(file_data)} bytes", stderr="")
            except Exception as e:
                print(f"[ADB_PROXY] Pull Failed: {e}")
                return CompletedProcess(args, 1, stdout="", stderr=str(e))
        else:
            return res_obj

    # === 场景 C: adb devices ===
    # 为了让 device.py 里的检查通过
    elif action == "devices":
        # 伪造一个设备
        fake_output = "List of devices attached\nlocal_shizuku_device\tdevice"
        return CompletedProcess(args, 0, stdout=fake_output, stderr="")

    # === 场景 D: adb connect/disconnect/kill-server ===
    # 假装成功
    elif action in ["connect", "disconnect", "kill-server", "start-server"]:
        return CompletedProcess(args, 0, stdout="Success", stderr="")

    # 其他未适配命令
    else:
        print(f"[ADB_PROXY] Unknown command: {clean_cmd}")
        return CompletedProcess(args, 1, stdout="", stderr=f"Unknown adb command: {action}")

def apply_patch():
    """应用补丁"""
    subprocess.run = adb_proxy_run
    print(">>> ADB Monkey Patch applied successfully! <<<")