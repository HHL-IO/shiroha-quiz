# Shiroha Quiz+

Shiroha Quiz+ 是基于开源项目 [reiqr/shiroha-quiz](https://github.com/reiqr/shiroha-quiz)（基线 `v2.8.23-beta` / Android 原生 `v0.9.29-native`）独立维护的原生 Android 增强分支，遵循 **GPL-3.0** 开源协议。

项目聚焦于 **8.8 寸安卓平板竖/横屏与普通安卓手机** 的日常触控刷题体验，保留并兼容原版 Shiroha Quiz 的完整题库导入、考试、离线 KaTeX 公式排版与备份格式。

---

## 核心增强功能

- **AI 题库整理与智能重排**：自动补全知识点标签、识别重复题、优化题库章节与做题顺序。
- **AI 薄弱点诊断**：按错题与学习记录聚合薄弱考点，支持一键靶向乱序刷题。
- **AI 举一反三变式题**：根据当前错题或薄弱考点生成同类变式题，支持换一批、看答案、收入题库与立刻加练。
- **统一「问 AI」多轮问答与草稿保持**：任意作答阶段均可拉起底部问答框并保留本题对话，横竖屏旋转不再丢失 AI 解析草稿，并可将满意的解析一键保存到题库。
- **错题本随机乱序**：支持随机洗牌排序与一键乱序刷题，避免位置记忆。
- **背题模式 Anki 闪卡遮罩**：默认遮罩答案自测，点击翻面后支持「未记住 / 模糊 / 已记住」三档记忆自评。
- **平板横屏双栏与手机适配**：宽屏横屏自动切换左侧 `NavigationRail` 与左右双栏练习布局，优化手机端选项排版与字体缩放。
- **高效刷题操作**：支持练习中删题、移出错题本、回退重选、答题卡并入顶部题号标签及选项震动反馈（默认开启）。
- **局域网无服务器双向同步**：同一 Wi-Fi 下首次手动配对后自动发现并增量同步，内置删除墓碑（`syncTombstones`）机制，支持删题与移出错题双向同步。
- **独立双开共存**：采用 `.plus` 包名后缀（`com.reqir.shirohaquiz.plus`），可与官方 `Shiroha Quiz` 并存安装；Debug 包首次启动内置综合测试题库。

---

## 环境要求与构建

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

构建产物：
- Debug：`apps/android/app/build/outputs/apk/native/debug/app-native-debug.apk`
- Release：`apps/android/app/build/outputs/shiroha-quiz/Shiroha-Quiz-Plus-v*-native-release.apk`

---

## 开源协议与致谢

- 本项目遵循 [GPL-3.0](./LICENSE) 开源协议，完整第三方组件许可声明见 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。
- 衷心感谢上游原项目 [reiqr/shiroha-quiz](https://github.com/reiqr/shiroha-quiz) 及其所有贡献者。
- 重要题库请定期导出备份；导出备份 JSON/ZIP 的格式标识与原版 Shiroha Quiz 保持完全兼容。
