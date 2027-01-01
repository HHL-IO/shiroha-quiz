# 项目级 `mobile-mcp` 多 Agent 统一配置说明

本仓库已将各主流 AI Agent 的**项目级 MCP 配置**入库，统一指向 `.mcp/run-mobile-mcp.cjs`，让不同 Agent 在同一项目里用同一套安卓真机/模拟器调试工具，无需逐个手动配置全局 MCP。

配置本身不含任何本机绝对路径（`command` 使用 PATH 中的 `node`，`args` 使用仓库相对路径 `.mcp/run-mobile-mcp.cjs`）；**约 87MB 的运行时依赖 `.mcp/mobile-mcp/` 已加入 `.gitignore`，不入库**。

## 一、首次克隆 / 换机器：只需一次准备

前置要求：本机已安装 **Node.js >= 20**（在 PATH 中可直接执行 `node`）与 Android SDK Platform-Tools（设置好 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`）。

在**仓库根目录**执行一次运行时安装（下载 `@mobilenext/mobile-mcp@1.0.24` 到本地忽略目录）：

```bash
npm install --prefix .mcp/mobile-mcp @mobilenext/mobile-mcp@1.0.24
```

随后用任意 Python 3 跑只读自检（零第三方依赖）：

```bash
python .mcp/smoke_test.py
```

自检通过输出示例：`[OK] initialize -> {'name': 'mobile-mcp', 'version': '1.0.24'}` + `[OK] tools/list -> 37 tools`（无在线设备时设备数为 0 并打印 WARN 也属正常，不代表 MCP 故障）。

> 本机（开发机）`.mcp/mobile-mcp/` 已预置包内容，无需重复安装；若部分客户端以非仓库根目录作为工作目录启动 stdio 导致找不到相对路径 `.mcp/run-mobile-mcp.cjs`，可仅在本机把对应配置 `args` 改为绝对路径（不要提交绝对路径）。

## 二、启动器做了什么（`.mcp/run-mobile-mcp.cjs`）

- 从环境变量 `ANDROID_HOME` / `ANDROID_SDK_ROOT`（缺失时探测 `%LOCALAPPDATA%\Android\Sdk`、`~/Android/Sdk`）解析 SDK，并自动把 `platform-tools`、`emulator` 前置加入 `PATH`（兼容 Windows `PATH`/`Path` 大小写键）。
- 自动定位并加载项目内 `mobile-mcp` 入口，兼容：
  1. `.mcp/mobile-mcp/lib/index.js`（直接解包/镜像包布局，本机当前方式）；
  2. `.mcp/mobile-mcp/node_modules/@mobilenext/mobile-mcp/lib/index.js`（`npm install --prefix` 布局）；
  3. 环境变量 `MOBILE_MCP_ENTRY` 指定的自定义入口。
- Windows 下优先使用本地随附的 `mobilecli-windows-amd64.exe`（存在时注入 `MOBILECLI_PATH`）。

## 三、已入库的各 Agent 项目级配置文件对照

| Agent | 配置文件 | 备注 |
| --- | --- | --- |
| **WorkBuddy 桌面版** | `.workbuddy/mcp.json`（按需本地生成） | 内容与根目录 `.mcp.json` 完全一致；首次使用前执行 `Copy-Item .mcp.json .workbuddy\mcp.json`（bash: `cp .mcp.json .workbuddy/mcp.json`）即可，`.workbuddy/` 不入库 |
| Claude Code / CodeBuddy CLI / Qoder / Cline / Roo | `.mcp.json` | 顶层键 `mcpServers`，含 `"type": "stdio"` |
| Cursor | `.cursor/mcp.json` | 顶层键 `mcpServers` |
| Trae / Trae CN | `.trae/mcp.json` | 需开启 Enable Project MCP |
| Gemini CLI | `.gemini/settings.json` | 顶层键 `mcpServers` |
| Antigravity（模板备份） | `.mcp/antigravity.mcp_config.json` | 仅作模板，本机若全局已启用同名 `mobile-mcp` 不要重复挂载 |
| VS Code / GitHub Copilot（未默认入库） | `.vscode/mcp.json` | 顶层键需改为 `servers` |
| OpenAI Codex（未默认入库） | `.codex/config.toml` | 添加 `[mcp_servers.mobile-mcp]`，`command = "node"`，`args = [".mcp/run-mobile-mcp.cjs"]` |

## 四、排障与使用红线

- **首次使用需人工批准信任**：WorkBuddy / Claude Code / Cursor 等首次加载项目级 MCP 都会弹安全审批，点击允许即可（无法也不应绕过）。
- **同一平板出现两条设备记录**：`adb devices` 若同时存在 `192.168.3.x:端口` 与 `adb-..._adb-tls-connect._tcp`，`mobile_list_available_devices` 会当成两台设备返回。清理办法：
  `adb disconnect "adb-... (x)._adb-tls-connect._tcp"`（序列号中间有空格，**必须整串传参，不要按空格截取**）；或调用工具时显式传 `device: "<IP:端口>"`。模拟器启动后另多一台 `emulator-5554` 属正常多设备，调用时同样建议指定 `device`。
- **真机数据安全红线**：真机平板（`REDMI K Pad`，`25079RPDCC`）存有真实学习数据，**严禁调用 `mobile_clear_app_data` / `mobile_uninstall_app`**，也严禁用 `mobile_install_app` 绕过签名校验或降级覆盖。真机装包统一走 `adb install -r -d`（或本机脚本 `install-wireless.ps1`）。模拟器 `emulator-5554` 是测试台，可自由清数据。
- 更多项目真机调试约定见仓库内 `docs/native/` 文档（根目录 `AGENTS.md` 为本地私有文件，不入库）。
