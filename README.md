<div align="center">

<img src="assets/promo4.jpg" width="820" alt="Shiroha Quiz+ Banner">

<br>

# Shiroha Quiz+

**为安卓平板与手机深度打磨的 AI 增强刷题工具**

*支持自定义题库导入 · AI 整理/诊断/选题/举一反三 · Anki 闪卡背题 · 局域网无服务器双向同步*

<p>
  <a href="https://github.com/HHL-IO/shiroha-quiz/releases/latest">
    <img src="https://img.shields.io/badge/Release-v0.9.30--plus-3D6096?style=flat-square&logo=android&logoColor=white" alt="Release">
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Jetpack Compose">
  <a href="https://github.com/reiqr/shiroha-quiz">
    <img src="https://img.shields.io/badge/Based%20on-reiqr%2Fshiroha--quiz-DF8CA9?style=flat-square&logo=github&logoColor=white" alt="Upstream">
  </a>
  <a href="./LICENSE">
    <img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square" alt="License GPL-3.0">
  </a>
</p>

<p>
  <a href="#-核心增强功能">✨ 核心增强</a> ·
  <a href="#-与原版核心对比">🆚 与原版对比</a> ·
  <a href="#-ai-学习闭环与局域网同步">🔄 同步与流程</a> ·
  <a href="#-下载安装与原版迁移">📦 安装与迁移</a> ·
  <a href="#-本地开发与构建">🛠️ 本地构建</a> ·
  <a href="#-开源协议与致谢">📄 协议与致谢</a>
</p>

</div>

---

> [!IMPORTANT]
> **当前发布版本：`v0.9.30-plus`**（基于上游 [`reiqr/shiroha-quiz`](https://github.com/reiqr/shiroha-quiz) 统一版 `v2.8.23-beta` / Android 原生 `v0.9.29-native` 独立维护）
>
> - 前往 **[GitHub Releases 下载最新签名正式版 APK](https://github.com/HHL-IO/shiroha-quiz/releases/latest)**（固定个人签名，后续版本可无痛覆盖更新）。
> - 使用独立包名 `com.reqir.shirohaquiz.plus`，可与原版 **Shiroha Quiz** 双开共存，且 **完整兼容原版备份 JSON/ZIP 格式**。

<img src="assets/shiroha_quiz_ui_assets_v2_cutout/illus_home_welcome.webp" width="150" align="right" alt="Shiroha Quiz+ Mascot" />

**Shiroha Quiz+** 是在原版优秀开源架构之上，面向 **8.8 寸安卓平板（竖屏 / 横屏）与普通安卓手机** 的真实触控刷题场景独立维护的增强分支。

它完整保留了原版的多格式题库导入（Word / Excel / TXT / JSON / 图片题）、模拟考试、章节管理、学习笔记、斩题与离线 KaTeX 公式排版能力，同时打通了 **「整理 → 诊断 → 选题 → 刷题 → 变式巩固 → 多端同步」** 的个人刷题闭环。

<br clear="right">

---

## ✨ 核心增强功能

### 🧠 AI 全流程学习辅助

- **AI 题库整理与智能重排**：根据语义自动归纳章节、补全知识点与难度标签、识别疑似重复题，并按由浅入深逻辑重排题序（不篡改原题干、选项与答案）。
- **按题库独立的 AI 薄弱点诊断**：结合错题次数、连对进度、单题耗时与个人错因笔记，按「全部 / 练习范围 / 指定题库」分别存储与自动切换展示诊断报告，并支持一键发起靶向乱序刷题。
- **AI 智能临时选题**：在 **练习设置页** 与 **错题本** 中直接告诉 AI 你的要求（如「从简单到难排序」「按知识点归类」），可选开关 **结合该范围的错题诊断报告**，生成仅本轮有效的临时题序，绝不覆盖源题库。
- **AI 举一反三变式题**：针对任意已提交题目或诊断出的薄弱模块生成同类变式题，支持换一批、看答案与收入题库；「立刻刷」采用**独立加练模式**，自动暂存当前练习进度（题序、已答、草稿与计时），练完或点「返回原练习」即可无缝回到原题，不会中断原练习。
- **统一「问 AI」多轮问答**：任意作答阶段均可拉起底部问答框，内置常用快捷语（点击或发送后自动收起），当前题目内保留对话记录，横竖屏旋转不再丢失 AI 解析草稿，并支持将满意的解析一键保存到题库。

### 📝 错题本与背题强化

- **错题本依附主题库展示**：默认直接以主题库卡片呈现各库错题数与未掌握数，并在题库列表与题库详情页新增直达本库错题本的快捷入口（仍保留「全部题库」与「练习范围」切换）。
- **错题随机乱序排序**：支持随机洗牌排序与一键乱序刷题，避免反复复习产生位置记忆。
- **背题模式 Anki 闪卡遮罩**：默认遮罩答案自测，点击翻面后支持「未记住 / 模糊 / 已记住」三档记忆自评，自动联动错题复习状态。
- **高效精简的刷题操作**：练习中支持删题、移出错题本、回退重选、选项震动反馈（默认开启）；答题卡并入顶部 `第 X / Y 题` 标签，界面更清爽。
- **学习时长真实计时**：累计学习与记录用时按逐题有效作答计时统计，不把提交后看解析、问 AI、切出页面或锁屏后台的墙钟时间算进去（考试保留倒计时口径）。
- **手写批注可控默认关**：手写批注与草稿区默认关闭，可在「我的 → 刷题偏好」或「外观偏好」一键开启，开启时支持触控笔与区域草稿。

### 📱 平板横屏双栏与手机适配

- **宽屏横屏自适应**：平板横屏自动切换左侧竖排 `NavigationRail` 与左右双栏练习布局（左侧作答，右侧切题与解析/AI 辅助），竖屏保留拇指易触达的底部操作栏，并将题目与选项置于更适合手指点选的黄金触达区。
- **手机端布局优化**：修复小屏选项排版与字体缩放，阅读与点击更舒适。
- **导航细节打磨**：底部导航顺序优化为 **首页 → 练习 → 分析 → 导入 → 我的**，并新增轻量弹性跳动与微光扩散点击微动画装饰。

### 🔄 局域网无服务器双向同步

- **零服务器依赖**：同一 Wi-Fi 下通过 mDNS 自动发现设备，首次手动配对后，同网段内可自动完成双向增量同步。
- **删除墓碑机制（`syncTombstones`）**：在另一台设备删题、删库、移出错题、取消收藏或斩题后，同步时不再被旧数据复活。

---

## 🆚 与原版核心对比

| 维度 | 原版 Shiroha Quiz (`v0.9.29-native`) | Shiroha Quiz+ (`v0.9.30-plus`) |
| :--- | :--- | :--- |
| **题库整理 & AI 排序** | 支持批量补解析 / 导入重构 | 新增知识点标签、难度归纳、查重与智能重排 |
| **薄弱点诊断** | 基础学习分析统计 | 新增 AI 薄弱点诊断报告，按题库独立存储与切换 |
| **AI 选题与变式题** | 常规随机 / 顺序抽题 | 新增 AI 临时选题（可联动诊断报告）与 AI 举一反三 |
| **问 AI 交互** | 内联追问 + 概念问答弹窗 | 统一底部「问 AI」+ 快捷语 + 单题记忆 + 旋转保留草稿 |
| **错题本组织** | 默认全部混合，下拉切库 | 默认依附主题库展示，题库页直达本库错题 + 随机乱序 |
| **背题模式** | 直接展示答案与解析 | 新增 Anki 风格闪卡遮罩与三档记忆自评 |
| **平板横屏 & 手机** | 偏手机竖屏居中布局 | 平板横屏 `NavigationRail` + 双栏练习、手机排版修正 |
| **多端无服务器同步** | 仅支持 WebDAV / 手动导入导出 | 新增局域网 mDNS 自动同步 + 删除墓碑双向合并 |
| **包名与共存** | `com.reqir.shirohaquiz` | `com.reqir.shirohaquiz.plus`（支持双开共存） |

---

## 🔄 AI 学习闭环与局域网同步

```mermaid
flowchart LR
    A["导入题库 / 原版备份 ZIP"] --> B["AI 题库整理与重排"]
    B --> C["练习 / 模拟考试 / 闪卡背题"]
    C --> D["主题库错题本 (支持乱序)"]
    D --> E["AI 薄弱点诊断 (按库独立报告)"]
    E --> F["AI 临时选题 / 举一反三"]
    F --> C
    C <-->|"同 Wi-Fi 增量合并 + 删除墓碑"| G["第二台设备 (手机 / 平板)"]
```

---

## 📦 下载安装与原版迁移

### 1. 下载安装

- 前往 **[Releases](https://github.com/HHL-IO/shiroha-quiz/releases/latest)** 下载 `Shiroha-Quiz-Plus-v*-native-release.apk`。
- Android 8.0+ 可直接安装，包名 `com.reqir.shirohaquiz.plus` 与原版互不冲突。
- 所有正式版均使用统一固定签名，**后续版本直接覆盖安装即可，不会丢失数据**。

> [!TIP]
> 若你的设备此前安装的是早期 **Debug 版**（覆盖提示签名冲突），只需做一次切换：在旧版 App 内「导出全部」备份 ZIP → 卸载旧版 → 安装正式版 → 导入备份（或与另一台已同步设备局域网同步）。此后即可长期无痛覆盖升级。

### 2. 从原版 Shiroha Quiz 无损迁移

1. 打开原版 **Shiroha Quiz** → **我的** → **数据管理** → 点击 **「导出全部」**（完整备份 ZIP）。
2. 打开 **Shiroha Quiz+** → **我的** → **数据管理** → 点击 **「导入题库」**，选择刚刚导出的 ZIP。
3. 题库、错题本、已刷进度、收藏夹、个人笔记与学习记录将一次性完整合入。

> [!NOTE]
> 请务必点击 **「导出全部」** 而非「导出题库」，后者仅包含题目本身，不含错题本与学习记录。

---

## 🛠️ 本地开发与构建

<details>
<summary><strong>展开查看环境要求与 Gradle 构建命令</strong></summary>

<br>

- **JDK 17**
- **Android SDK 34**（`platforms;android-34`、`build-tools;34.0.0`）

在 `apps/android` 目录下执行：

```powershell
# 运行原生单元测试
.\gradlew.bat :app:testNativeDebugUnitTest

# 构建 Debug APK
.\gradlew.bat :app:assembleNativeDebug

# 构建签名 Release APK（需配置本地 keystore.properties，切勿提交密钥）
.\gradlew.bat :app:assembleNativeRelease
```

构建产物位置：
- Debug：`apps/android/app/build/outputs/apk/native/debug/app-native-debug.apk`
- Release：`apps/android/app/build/outputs/shiroha-quiz/Shiroha-Quiz-Plus-v*-native-release.apk`

工程结构说明见 [apps/android/README.md](./apps/android/README.md)。

</details>

---

## 📄 开源协议与致谢

- 本项目遵循 **[GPL-3.0](./LICENSE)** 开源协议，完整第三方组件许可声明见 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。
- 衷心感谢上游原项目 **[reiqr/shiroha-quiz](https://github.com/reiqr/shiroha-quiz)** 及其所有贡献者打下的优秀基础。
- 已向上游提交并反馈的通用改进：
  - Bug 修复 PR：[#171 修复 `AiHeaders` 正则右花括号导致的 Android 端崩溃](https://github.com/reiqr/shiroha-quiz/pull/171)
  - 功能建议 Issue：[#169 错题本随机乱序](https://github.com/reiqr/shiroha-quiz/issues/169) · [#170 平板与大屏横屏自适应](https://github.com/reiqr/shiroha-quiz/issues/170)
  - Bug 反馈 Issue：[#172 跨时段「继续本轮」累加墙钟时间导致累计学习与记录用时虚高](https://github.com/reiqr/shiroha-quiz/issues/172)

<br>

<div align="center">
  <sub>本应用仍处于持续迭代阶段，重要题库请定期备份。祝你刷题高效、早日上岸 ✨</sub>
</div>
