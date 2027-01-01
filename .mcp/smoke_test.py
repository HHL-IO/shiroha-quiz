"""项目 mobile-mcp 连通性自检（仅使用 Python 标准库，只执行只读调用，不触碰任何设备数据）。

用法（任意 Python 3，无需安装第三方包；确保 PATH 中存在 node）：
    python .mcp/smoke_test.py
"""
import json
import os
import queue
import shutil
import subprocess
import sys
import threading
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NODE = os.environ.get("MOBILE_MCP_NODE") or shutil.which("node") or "node"
WRAPPER = os.path.join(ROOT, ".mcp", "run-mobile-mcp.cjs")


def main() -> int:
    env = os.environ.copy()
    proc = subprocess.Popen(
        [NODE, WRAPPER],
        cwd=ROOT,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        env=env,
        bufsize=0,
    )
    q_out = queue.Queue()

    def pump(stream, q):
        try:
            for line in stream:
                s = line.decode("utf-8", "replace").strip()
                if s:
                    q.put(s)
        except Exception as exc:  # pragma: no cover
            q.put(f"<reader-error: {exc}>")

    threading.Thread(target=pump, args=(proc.stdout, q_out), daemon=True).start()
    threading.Thread(target=pump, args=(proc.stderr, queue.Queue()), daemon=True).start()

    def call_rpc(req_id, method, params, timeout=60):
        proc.stdin.write(json.dumps({"jsonrpc": "2.0", "id": req_id, "method": method, "params": params}).encode() + b"\n")
        proc.stdin.flush()
        deadline = time.time() + timeout
        while time.time() < deadline:
            try:
                line = q_out.get(timeout=0.5)
            except queue.Empty:
                if proc.poll() is not None:
                    raise RuntimeError(f"MCP 子进程提前退出，code={proc.returncode}")
                continue
            try:
                msg = json.loads(line)
            except json.JSONDecodeError:
                continue
            if msg.get("id") == req_id:
                if "error" in msg:
                    raise RuntimeError(f"JSON-RPC error: {msg['error']}")
                return msg.get("result", {})
        raise TimeoutError(f"等待 {method} 响应超时")

    try:
        init = call_rpc(1, "initialize", {
            "protocolVersion": "2024-11-05",
            "capabilities": {},
            "clientInfo": {"name": "mobile-mcp-smoke", "version": "1.0.0"},
        }, timeout=30)
        print(f"[OK] initialize -> {init.get('serverInfo')}, protocol={init.get('protocolVersion')}")

        proc.stdin.write(b'{"jsonrpc":"2.0","method":"notifications/initialized"}\n')
        proc.stdin.flush()

        tools = call_rpc(2, "tools/list", {}).get("tools", [])
        print(f"[OK] tools/list -> {len(tools)} tools")
        names = {t.get("name") for t in tools}
        if "mobile_list_available_devices" not in names:
            raise RuntimeError("缺少 mobile_list_available_devices 工具")

        call = call_rpc(3, "tools/call", {"name": "mobile_list_available_devices", "arguments": {}})
        text = "\n".join(c.get("text", "") for c in (call.get("content") or []) if isinstance(c, dict))
        payload = json.loads(text)
        devices = payload.get("devices", [])
        android_online = [d for d in devices if d.get("platform") == "android" and d.get("state") == "online"]
        print(f"[OK] mobile_list_available_devices -> {len(devices)} devices ({len(android_online)} online android)")
        for d in devices:
            print(f"     - {d.get('name')} ({d.get('model')}) id={d.get('id')} state={d.get('state')}")
        if len(devices) != len({d.get("id") for d in devices}) or (len(android_online) > 1 and all(d.get("model") == android_online[0].get("model") for d in android_online)):
            print("[WARN] 检测到同一台设备出现多条传输记录（如 IP:端口 与 mDNS 序列号）。"
                  "建议 adb disconnect \"<完整mDNS序列号>\" 清理，或调用工具时显式指定 device 参数。")
        if not android_online:
            print("[WARN] 当前无在线 Android 设备（真机无线调试未开或模拟器未启动时属正常）。")
        return 0
    finally:
        try:
            proc.stdin.close()
        except Exception:
            pass
        proc.terminate()
        try:
            proc.wait(timeout=5)
        except subprocess.TimeoutExpired:
            proc.kill()


if __name__ == "__main__":
    sys.exit(main())
