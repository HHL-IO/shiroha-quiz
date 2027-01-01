#!/usr/bin/env node
"use strict";

const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");

// 解析 Android SDK 路径：优先环境变量，其次各平台默认安装位置，最后本机历史默认路径兜底
const sdkCandidates = [
  process.env.ANDROID_HOME,
  process.env.ANDROID_SDK_ROOT,
  process.env.LOCALAPPDATA ? path.join(process.env.LOCALAPPDATA, "Android", "Sdk") : null,
  path.join(os.homedir(), "Android", "Sdk"),
  "D:\\Dev\\Env\\android-sdk",
].filter(Boolean);

const sdkRoot = sdkCandidates.find((dir) => fs.existsSync(dir));
if (sdkRoot) {
  process.env.ANDROID_HOME = sdkRoot;
  process.env.ANDROID_SDK_ROOT = sdkRoot;
  const extraDirs = [
    path.join(sdkRoot, "platform-tools"),
    path.join(sdkRoot, "emulator"),
  ].filter((d) => fs.existsSync(d));
  const currentPath = process.env.PATH || process.env.Path || "";
  const lowerCurrent = currentPath.toLowerCase();
  const toPrepend = extraDirs.filter((d) => !lowerCurrent.includes(d.toLowerCase()));
  if (toPrepend.length > 0) {
    const merged = [...toPrepend, currentPath].filter(Boolean).join(path.delimiter);
    process.env.PATH = merged;
    if ("Path" in process.env) {
      process.env.Path = merged;
    }
  }
}

const localMobileCli = path.join(
  __dirname,
  "mobile-mcp",
  "node_modules",
  "@mobilenext",
  "mobilecli-windows-amd64",
  "mobilecli-windows-amd64.exe"
);
if (!process.env.MOBILECLI_PATH && fs.existsSync(localMobileCli)) {
  process.env.MOBILECLI_PATH = localMobileCli;
}

// 兼容两种运行时布局：
// 1) 直接把 @mobilenext/mobile-mcp 包内容放进 .mcp/mobile-mcp/（本机当前布局）
// 2) 在新机器执行 npm install --prefix .mcp/mobile-mcp @mobilenext/mobile-mcp@1.0.24
const entryCandidates = [
  process.env.MOBILE_MCP_ENTRY,
  path.join(__dirname, "mobile-mcp", "lib", "index.js"),
  path.join(__dirname, "mobile-mcp", "node_modules", "@mobilenext", "mobile-mcp", "lib", "index.js"),
  process.env.APPDATA
    ? path.join(process.env.APPDATA, "npm", "node_modules", "@mobilenext", "mobile-mcp", "lib", "index.js")
    : null,
].filter(Boolean);

const entry = entryCandidates.find((p) => fs.existsSync(p));
if (entry) {
  require(entry);
} else {
  console.error(
    "[mobile-mcp] 未找到运行时入口。请先在仓库根目录执行：\n" +
      "  npm install --prefix .mcp/mobile-mcp @mobilenext/mobile-mcp@1.0.24\n" +
      "或通过环境变量 MOBILE_MCP_ENTRY 指定 lib/index.js 绝对路径。"
  );
  process.exit(1);
}
