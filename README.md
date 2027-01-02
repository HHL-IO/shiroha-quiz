<div align="center">

<img src="assets/promo4.jpg" width="820" alt="Shiroha Quiz+ Banner">

<br>

# Shiroha Quiz+

**为安卓平板、手机与桌面浏览器深度打磨的 AI 增强刷题工具（Android 原生 + Web Plus 双端）**

*支持自定义题库导入 · AI 整理/诊断/选题/举一反三 · 原位填空与图文表格适配 · 点阵演算草稿纸 · Anki 闪卡背题 · 局域网双端同步*

<p>
  <a href="https://hhl-io.github.io/shiroha-quiz/">
    <img src="https://img.shields.io/badge/Web%20Online-GitHub%20Pages-0EA5E9?style=flat-square&logo=githubpages&logoColor=white" alt="Web Online">
  </a>
  <a href="https://github.com/HHL-IO/shiroha-quiz/releases/latest">
    <img src="https://img.shields.io/badge/Release-v0.9.34--plus-3D6096?style=flat-square&logo=android&logoColor=white" alt="Release">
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
  <a href="#-下载安装与原版迁移">📦 在线体验与安装</a> ·
  <a href="#-本地开发与构建">🛠️ 本地构建</a> ·
  <a href="#-开源协议与致谢">📄 协议与致谢</a>
</p>

</div>

---

> [!IMPORTANT]
> **当前发布版本：Android `v0.9.34-plus` / Web Plus 在线版**（基于上游 [`reiqr/shiroha-quiz`](https://github.com/reiqr/shiroha-quiz) 统一版 `v2.8.23-beta` / Android 原生 `v0.9.29-native` 与 Web `v0.8.24-alpha` 独立维护）
>
> - **Web Plus 在线版（免安装）**：直接访问 **[https://hhl-io.github.io/shiroha-quiz/](https://hhl-io.github.io/shiroha-quiz/)**（由 `dev/shiroha-plus` 分支经 GitHub Pages 自动发布；内置「图文适配测试题库」与「代码与闪卡测试题库」，可一键加载体验）。
> - **Android 正式版 APK**：前往 **[GitHub Releases 下载最新签名正式版 APK](https://github.com/HHL-IO/shiroha-quiz/releases/latest)**（固定个人签名，后续版本可无痛覆盖更新）。
> - 使用独立包名 `com.reqir.shirohaquiz.plus`，可与原版 **Shiroha Quiz** 双开共存，且 **完整兼容原版备份 JSON/ZIP 格式**。
> - **分支说明**：Android 正式签名 APK 最新 Release 为 `v0.9.34-plus`，全面重构学习分析主页与统计/效率/考试/薄弱/复盘/AI 诊断子页，并包含图文导入核对工作台、AI 识图录题、单行看图工具栏、PTA 分题型进度、填空原位输入、全域双模批注与点阵草稿纸、**原生图文题目 P0–P2 全链路**等原生增强；`dev/shiroha-plus` 分支继续作为下一版开发线。

<img src="assets/shiroha_quiz_ui_assets_v2_cutout/illus_home_welcome.webp" width="150" align="right" alt="Shiroha Quiz+ Mascot" />

**Shiroha Quiz+** 是在原版优秀开源架构之上，面向 **8.8 寸安卓平板（竖屏 / 横屏）、普通安卓手机与桌面浏览器** 的真实刷题场景独立维护的双端增强分支。

它完整保留了原版的多格式题库导入（Word / Excel / TXT / JSON / 图片题）、模拟考试、章节管理、学习笔记、斩题与离线 KaTeX / MathJax 公式排版能力，同时打通了 **「整理 → 诊断 → 选题 → 刷题 → 变式巩固 → 多端同步」** 的个人刷题闭环。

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
- **错题排序与乱序**：支持「最近错 / 最早错 / 错误次数 / 掌握程度 / 随机乱序」五种排序；「最早错」与「最近错」互为反序，便于先消化最久没复习的错题，随机排序可一键重新洗牌并联动乱序刷题。
- **背题模式 Anki 闪卡遮罩**：默认遮罩答案自测，点击翻面后支持「未记住 / 模糊 / 已记住」三档记忆自评，自动联动错题复习状态。
- **高效精简的刷题操作**：练习中支持删题、移出错题本、回退重选、选项震动反馈（默认开启）；答题卡并入顶部 `第 X / Y 题` 标签，界面更清爽。
- **学习时长真实计时**：累计学习与记录用时按逐题有效作答计时统计，不把提交后看解析、问 AI、切出页面或锁屏后台的墙钟时间算进去（考试保留倒计时口径）。
- **手写批注可控默认关**：手写批注与草稿区默认关闭，可在「设置 → 刷题偏好」或「外观偏好」一键开启（Plus 底部齿轮标签已由「我的」更名「设置」），开启时支持触控笔与区域草稿。

### 💻 代码题库适配与题库更新

- **代码块智能排版与语法高亮**：自动识别题干、选项与显式 ```` ```java ```` 围栏中的混排/拍平代码，按花括号层级缩进，采用 IDEA 风格浅色（IntelliJ 蓝/绿）与深色（Darcula）配色高亮和等宽字体。**只调整显示空白、绝不改动题库原文与非空白字符**，不会把「找语法错误」的题目悄悄改对。
  - **解析与问 AI 原位着色**：解析、AI 补解析、追问记录等说明文字不再自动切成代码块或重排换行，只在原文上给 Java 关键字、字符串、注释、注解等着色（不再把「接口方法默认 public abstract」这类说明误判成代码卡片）；解析中的显式围栏去掉标记后按原始空白显示为轻量高亮块（仅复制，不重缩进、不折叠、无横滑切换）。
  - 代码卡片内置 **「横滑查看 / 自动换行」** 切换，且**只在当前确有某行文本超出代码框显示宽度时**才出现该按钮；**超长代码折叠**（超过 22 行折叠为前 20 行，底部整条分隔栏——含略深的分隔线——整行任意位置可点击展开或收起）与 **一键复制**。
  - **代码字号五档滑块与实时预览**：在「外观偏好 → 阅读显示 → 代码字体大小」通过滑块选择 13 / 15 / 17 / 19 / 21sp 五档（小 / 偏小 / 标准 / 偏大 / 特大），滑块正上方实时刷新同高亮样式预览，也可在「代码块智能排版」开关里整体切回纯文本。
- **题库覆盖更新、保留错题**：针对「题库有问题、拿修正版文件重导覆盖但又想保住错题集」的场景，导入页「确认写入」新增 **「更新题库」** 模式（区别于新建与追加）。
  - **新旧题三轮自动对齐继承 ID**（规范化题干精确匹配 → 高相似度题干匹配防漏题错位 → 同题号+相似度兜底改字），错题次数、掌握状态、连对记录、错答记录、收藏、笔记与已练标记全部保留，仅刷新为修正后的题目内容与章节结构。
  - **双保险**：默认开启「保留未匹配的旧错题与收藏」防漏题误删；覆盖前自动写入独立快照文件，覆盖后可 **「一键撤销回滚」**（重启后仍可撤销）。

### 📱 平板横屏双栏与手机适配

- **宽屏横屏与竖屏自适应**：平板横屏左侧为 **5 个图标整体垂直居中** 的紧凑 `NavigationRail` 与紧凑「练习模式」标题；右侧栏改为**上方直接显示完整解析结果卡**（状态胶囊、回退/错题/举一反三、解析与 AI 解析，内部独立滚动），**中下部叠「查看解析 / 问 AI」**，**最底部一行紧凑固定「上一题 / 提交答案 / 下一题」**。竖屏下短题自动居中于标题与底部提交栏之间、长代码题紧贴标题向下舒展，焦点始终在屏幕中段。
- **轻稳的左右滑切题**：松手触发切题瞬间同步归零位移、立即回到题顶，不再出现「新题从偏移侧生成再回弹滑入」的晕眩感；「设置 → 刷题偏好 → 练习辅助 → 滑动手势反馈」支持 **轻跟手** 与 **零位移** 两档调节。
- **手机端布局优化**：修复小屏选项排版与字体缩放，阅读与点击更舒适。
- **导航细节打磨**：底部导航顺序优化为 **首页 → 练习 → 分析 → 导入 → 设置**，五个导航图标带独立定制点击微动画。

### ✏️ 原位填空、分题型进度与点阵草稿纸（双端）

- **PTA 风格分题型进度概览与顶栏一键切换**：题库内按单选 / 多选 / 判断 / 填空等分题型展示已练进度，练习顶部支持一键切换题型继续作答。
- **填空题题干与代码块原位内联输入**：将 `____` / 空括号直接渲染为行内输入框（支持题干、代码块与 Markdown 管道表格内填空），回车顺延切空、逐空判分着色，并自动归一化空格与中英文逗号（如 `A, B` / `A，B` / `A,B` 均可判对）。
- **点阵演算草稿纸与全域双模手写批注**：Android 端重构手写批注工具栏、全域双模书写引擎与可调高度点阵草稿纸；Web 端支持沉浸练习点阵草稿纸、模拟考试悬浮草稿抽屉与移动端/暗色模式响应式适配。
- **筛选面板视觉重构与快捷体验**：Android 练习选择页与错题本筛选栏全面重构（语义图标、等宽栅格、题库列表折叠）；Web 端支持首页指标卡片直达、错题本主题库卡片、AI 追问快捷语、回退重选与 `?` 快捷键速查。

### 🖼️ 双端通用图文与表格全链路适配

> Web Plus 端已随在线版发布；原生 Android 端 P0（协议 + 原位渲染 + 灯箱）、P1（粘贴导入 + 图片治理）与 P2（三态对照 + 偏好记忆、孤儿图片回收、内置测试题库）已随 `v0.9.32-plus` 签名 APK 正式发布。

- **原位插图与解析配图隔离**：支持标准 `[[SHIROHA_IMAGE:img_0001]]` 占位符按正文原位混排图片，兼容旧版题尾结构化图；解析专属图与题干严格隔离（答题前不泄露，交卷/看答案后展示）；同一张图只以位置标记引用一次（`images` 单份存储），避免题干内联 base64 与 `images` 双份挤占本地配额。
- **高清灯箱与暗色护眼**：支持 50%–500% 跟手缩放（滚轮按指针位置/触控板捏合连续缩放，平移有边界）、拖拽平移、`1:1`（原图尺寸仍保留完整白底托盘）、多图左右切换（只翻本题题图，不混入解析图）与 `Esc` 关闭；透明黑线图在暗色模式下自动垫白底托盘，灯箱内置一键「反色」与「白底/深底」切换。
- **Android 原生对齐**：原生练习/考试页题干与解析区同样原位混排图片，解析图隔离、缺失图提示 `[图片缺失：id]`、旧题尾图兜底；图片灯箱支持双指捏合/按钮 25% 步进（50%–500%）、有界平移、`1:1` 原像素、白底托盘随整块缩放、反色、多图翻页；图片按目标尺寸采样解码，避免多图题 OOM。
- **三态对照看图（双端）**：支持 **顶部吸顶 / 横屏左图右题分栏（Web ≥1120px、Android 横屏 ≥960dp 且回退吸顶）/ 可拖拽浮窗**（考试页提供浮窗对照）；反色 / 白底 / 对照模式刷新后记忆，同题切换保留缩放与当前图、切到无图题自动收起；Android 横屏右侧解析面板同样原位渲染解析配图。
- **高效录入与存储治理**：Web 支持导入页与编辑弹窗题干/解析 `Ctrl+V` 直接粘贴截图、通用网页富文本 HTML 粘贴（自动转换 `<table>` 为 Markdown 表格、`<input>` 为 `____`、`<img>` 为占位符与待补图槽位）、编辑弹窗实时效果预览、图片自适应二次压缩与「设置 / 导出」本地存储占用进度条；**Android 原生**导入页与编辑题库页题干/解析均支持剪贴板网页富文本/截图粘贴、待补图槽位、可选外链抓取（默认关闭）、SHA-256 去重单份落盘、本地图片占用统计，以及**孤儿图片自动（删题库/24h 启动兜底）与手动差集回收**（带活跃草稿保护）。
- **触屏与键盘可用性（Web）**：触屏设备上图内「固定对照 / 放大」工具条常显于图片下方（不依赖 hover），桌面端工具条移到卡片上沿不遮图；题图支持 `Tab` 聚焦后按 `Enter / Space` 放大，灯箱与图钉按钮补齐 `aria-pressed / aria-expanded / aria-live` 状态，关闭灯箱后焦点归还。
- **内置测试题库一键加载（双端）**：Web 在「管理题库」底部与「导入题库」提供图文/代码闪卡测试题库入口；Android 在导入页「图文粘贴与录入」卡片提供「一键加载图文测试题库」（与 Web 同源的 5 题图文样例，自动落盘图片并进入练习），零门槛体验全套能力。

### 🔄 局域网无服务器双向同步

- **零服务器依赖**：同一 Wi-Fi 下通过 mDNS 自动发现设备，首次手动配对后，同网段内可自动完成双向增量同步。
- **Android + Web Plus 互传**：Web Plus 版与 Android Plus 版已打通同网段无服务器双向同步（桌面端可配合内置轻量桥接脚本 `apps/web/plus/LanSyncBridge.cs` 与手机/平板互传，共享 `syncTombstones` 删除墓碑机制）。
- **删除墓碑机制（`syncTombstones`）**：在另一台设备删题、删库、移出错题、取消收藏或斩题后，同步时不再被旧数据复活。

---

## 🆚 与原版核心对比

| 维度 | 原版 Shiroha Quiz (`v0.9.29-native`) | Shiroha Quiz+ (`v0.9.34-plus`) |
| :--- | :--- | :--- |
| **Web 在线版 & Plus 扩展** | 仅基础桌面 Web 版 | **GitHub Pages 在线即用**，独立 `apps/web/plus/` 扩展层对齐原生核心增强 |
| **题库整理 & AI 排序** | 支持批量补解析 / 导入重构 | 新增知识点标签、难度归纳、查重与智能重排 |
| **薄弱点诊断** | 基础学习分析统计 | 新增 AI 薄弱点诊断报告，按题库独立存储与切换 |
| **AI 选题与变式题** | 常规随机 / 顺序抽题 | 新增 AI 临时选题（可联动诊断报告）与 AI 举一反三 |
| **问 AI 交互** | 内联追问 + 概念问答弹窗 | 统一底部「问 AI」+ 快捷语 + 单题记忆 + 旋转保留草稿 |
| **错题本组织** | 默认全部混合，下拉切库 | 默认依附主题库展示，题库页直达本库错题 + 随机乱序 / 最早错排序 |
| **背题模式** | 直接展示答案与解析 | 新增 Anki 风格闪卡遮罩与三档记忆自评 |
| **填空与分题型练习** | 题干与作答输入框分离 | **双端**原位内联填空（Web 支持表格内填空与逗号空白归一化）+ PTA 分题型进度与顶栏一键切题型 |
| **图文与表格适配（双端）** | 图片固定集中展示 | **Web 全量**：`[[SHIROHA_IMAGE:...]]` 原位混排、解析配图隔离、50%–500% 跟手灯箱与反色/白底托盘、吸顶/分栏/浮窗对照（偏好记忆）、触屏常显工具条与键盘无障碍、HTML/截图粘贴、单份图片存储与占用去重。<br>**Android（v0.9.34-plus 已发布）**：原位混排、解析隔离（含横屏解析面板）、题尾兜底、多图灯箱（捏合/1:1/反色/白底托盘/翻页）、吸顶/横屏分栏/浮窗三态对照与偏好记忆、导入页与编辑题库页剪贴板 HTML/截图粘贴与待补图、SHA-256 去重与孤儿图片差集回收、内置 5 题图文测试题库一键加载 |
| **草稿纸与批注** | 基础手写批注 | **双端**点阵演算草稿纸（Android 全域双模手写批注重构 / Web 练习与考试悬浮草稿抽屉） |
| **平板横屏 & 手机** | 官方横屏双栏布局 | 解析优先右栏 + 底部单行切题提交栏 + 5 项居中侧栏；竖屏居中/贴顶自适应 |
| **题库纠错更新** | 重新导入容易追加重复或丢失错题 | **更新题库模式**：覆盖题目内容同时继承错题/收藏/笔记/已练并支持一键撤销 |
| **代码题库阅读** | 代码与普通文本同样比例字体混排 | 自动代码块分块、IDEA 配色高亮、解析原位着色、横滑按需出现、折叠条整行可点与五档字号实时预览滑块 |
| **多端无服务器同步** | 仅支持 WebDAV / 手动导入导出 | 新增局域网 mDNS 自动同步（兼容 Android ↔ Web Plus）+ 删除墓碑双向合并 |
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
    C <-->|"同 Wi-Fi 增量合并 + 删除墓碑"| G["第二台设备 (手机 / 平板 / Web Plus)"]
```

---

## 📦 下载安装与原版迁移

### 0. 在线体验 Web Plus（免安装）

- 直接在浏览器打开 **[https://hhl-io.github.io/shiroha-quiz/](https://hhl-io.github.io/shiroha-quiz/)**（由 `dev/shiroha-plus` 分支经 GitHub Pages 自动发布，更新后可按 `Ctrl+Shift+R` 强制刷新缓存）。
- 在 **「管理题库」** 底部或 **「导入题库」** 右上角可一键加载 **「图文与表格适配测试题库」** 或 **「代码与闪卡测试题库」**，立即体验全部新功能。

### 1. 下载安装（Android）

- 前往 **[Releases](https://github.com/HHL-IO/shiroha-quiz/releases/latest)** 下载 `Shiroha-Quiz-Plus-v*-native-release.apk`。
- Android 8.0+ 可直接安装，包名 `com.reqir.shirohaquiz.plus` 与原版互不冲突。
- 所有正式版均使用统一固定签名，**后续版本直接覆盖安装即可，不会丢失数据**。

> [!TIP]
> 若你的设备此前安装的是早期 **Debug 版**（覆盖提示签名冲突），只需做一次切换：在旧版 App 内「导出全部」备份 ZIP → 卸载旧版 → 安装正式版 → 导入备份（或与另一台已同步设备局域网同步）。此后即可长期无痛覆盖升级。

### 2. 从原版 Shiroha Quiz 无损迁移

1. 打开原版 **Shiroha Quiz** → **我的** → **数据管理** → 点击 **「导出全部」**（完整备份 ZIP）。
2. 打开 **Shiroha Quiz+** → **设置** → **数据管理** → 点击 **「导入题库」**，选择刚刚导出的 ZIP（Plus 底部齿轮标签已更名为「设置」；若为重导修正后的同库文件想保留错题，可在导入解析后选择「更新题库」模式）。
3. 题库、错题本、已刷进度、收藏夹、个人笔记与学习记录将一次性完整合入。

> [!NOTE]
> 请务必点击 **「导出全部」** 而非「导出题库」，后者仅包含题目本身，不含错题本与学习记录。

---

## 🛠️ 本地开发与构建

<details>
<summary><strong>展开查看环境要求、Android Gradle 与 Web Plus 测试命令</strong></summary>

<br>

#### Android 原生 Plus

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

#### Web Plus 本地预览与单元测试

扩展源码位于 `apps/web/plus/`，内置测试题库位于 `apps/web/data/plus-demo/`：

```bash
# 运行 Web 端全部 25 个单元测试套件（Node.js 22+）
node --test apps/web/tests/*.test.cjs

# 本地静态预览 Web 版
python3 -m http.server 8765 -d apps/web
```

工程结构说明见 [apps/android/README.md](./apps/android/README.md) 与 [docs/universal/架构说明.md](./docs/universal/架构说明.md)。

</details>

---

## 📄 开源协议与致谢

- 本项目遵循 **[GPL-3.0](./LICENSE)** 开源协议，完整第三方组件许可声明见 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。
- 衷心感谢上游原项目 **[reiqr/shiroha-quiz](https://github.com/reiqr/shiroha-quiz)** 及其所有贡献者打下的优秀基础。
- 已向上游提交并反馈的通用改进：
  - Bug 修复 PR：[#171 修复 `AiHeaders` 正则右花括号导致的 Android 端崩溃](https://github.com/reiqr/shiroha-quiz/pull/171)
  - 功能建议 Issue：[#169 错题本随机乱序](https://github.com/reiqr/shiroha-quiz/issues/169) · [#170 平板与大屏横屏自适应](https://github.com/reiqr/shiroha-quiz/issues/170)
  - Bug 反馈 Issue：[#172 跨时段「继续本轮」累加墙钟时间导致累计学习与记录用时虚高](https://github.com/reiqr/shiroha-quiz/issues/172)（上游作者已采纳，在 `v0.9.31-native` / 统一版 `v2.8.25-beta` 修复）
  - Bug 修复 PR：[#173 修复滑动切题后新题回弹滑入与非宽屏切题不回到顶部](https://github.com/reiqr/shiroha-quiz/pull/173)（已合并）
  - 功能建议 Issue：[#174 导入时支持「更新已有题库但保留错题本与学习进度」](https://github.com/reiqr/shiroha-quiz/issues/174)
  - 功能补齐 PR：[#179 Web 端导入支持「更新已有题库」、逐题确认与撤销](https://github.com/reiqr/shiroha-quiz/pull/179)
  - 功能建议 Issue：[#180 双端支持代码题库智能排版与语法高亮（可选开关，不改动题库原文）](https://github.com/reiqr/shiroha-quiz/issues/180)
  - 功能实现 PR：[#181 Web 端支持代码高亮与排版开关及解析原位着色](https://github.com/reiqr/shiroha-quiz/pull/181) · [#182 Android 原生端支持代码高亮与排版开关及解析原位着色](https://github.com/reiqr/shiroha-quiz/pull/182)
  - Bug 反馈 Issue：[#183 原生 Android：导入含 `data:image` 图片的 JSON 题库/备份时，不同题同名或空 id 图片落盘互相覆盖导致串图](https://github.com/reiqr/shiroha-quiz/issues/183)

<br>

<div align="center">
  <sub>本应用仍处于持续迭代阶段，重要题库请定期备份。祝你刷题高效、早日上岸 ✨</sub>
</div>
