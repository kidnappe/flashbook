# 纸牌书 · FlashBook

> 离线优先的 Android 教材阅读与闪卡复习工具：把本地教材、FSRS-6 闪卡和概念知识网络放进同一个书架。

<p align="center">
  <img src="docs/screenshots/shelf.png" alt="书架页与收藏小组件" width="30%" />
  <img src="docs/screenshots/favorite.png" alt="收藏回廊" width="30%" />
  <img src="docs/screenshots/about.png" alt="关于页与更新记录" width="30%" />
</p>

纸牌书把「读教材 → 抽概念 → 复习 → 收藏 → 同步」做成一个完整的本地 Android 应用：

- 内置 Markdown 阅读器，按页阅读教材，支持仿真 / 覆盖 / 滚动三种翻页方式；
- 基于 FSRS-6 的闪卡复习，按书隔离队列，多种轮转样式与翻面交互；
- 卡片可以展开成多层次概念卡、知识结构卡和概念脑图，支持挖空与全局搜索；
- 长按卡片即可收藏或销毁，收藏页有独立的回廊式轮播与暖色视觉；
- 书架页提供学习进度 / 考试时间 / 收藏入口三页堆叠小组件；
- 支持局域网双端同步与 OneDrive 同步，数据默认只保存在本机。

---

## 目录

- [功能](#功能)
- [快速开始](#快速开始)
- [项目结构](#项目结构)
- [工作原理](#工作原理)
- [数据与隐私](#数据与隐私)
- [开发与测试](#开发与测试)
- [已知限制](#已知限制)
- [参与贡献](#参与贡献)
- [许可证](#许可证)
- [第三方组件](#第三方组件)

---

## 功能

### 阅读与书架

- **本地教材**：内置《思想政治教育方法论》《社会学概论》等 Markdown 教材，按章节与页码组织。
- **精确分页**：基于 `TextMeasurer` 的分页排版，字号、行距、字体变化后保持阅读位置。
- **阅读体验**：仿真 / 覆盖 / 滚动三种翻页方式，四种纸张背景主题，支持目录、书内搜索与锚点跳转。
- **书架页**：3D 书架轮转 + 书籍网格，记录阅读进度与阅读时长，支持阅读 / 卡片模式切换。
- **堆叠小组件**：学习进度、考试时间安排、收藏入口三页，上下滑动切换，状态持久化。

### 闪卡复习

- **FSRS-6 调度**：纯 Kotlin 实现 FSRS-6 调度器，混合学习步骤，支持每日新卡上限与目标保留率。
- **队列驱动**：到期学习卡 → 到期复习卡 → 新卡的队列规划，评分后自动推进。
- **多种轮转样式**：层叠、封面、扇形、滚轮、立方、窥视、打散、过冲等样式，可在设置中切换。
- **卡片尺寸与触感**：小 / 中 / 大 / 特大四档卡片尺寸，多档震动反馈。
- **卡片元素**：挖空显隐、子项 / 孙项折叠、已看次数、出处跳转教材原页。

### 概念知识网络

- **多层次概念卡**：母概念 → 子概念 → 孙概念逐层展开，可进入单层查看详情与出处。
- **知识结构卡**：以分层结构展示方法论体系，点击层次展开细节。
- **概念脑图与知识节点**：从卡片进入脑图与节点浮层，查看概念之间的关系与教材出处。
- **全局搜索**：按书籍、卡片与字段搜索，支持高亮定位。

### 收藏回廊

- **收藏入口**：卡片页目录中的“收藏”进入收藏专属回廊，默认展示当前书籍的收藏。
- **手势**：长按卡片中部下滑收藏 / 取消收藏，上滑销毁并支持撤回；左下角左抛、右下角右抛，越过屏幕中线触发。
- **收藏页**：独立轮播、无评分栏、目录只展示本书收藏，大标题切换书籍。
- **视觉**：红色书签标记、暖玫色背景、弯曲丝带与金色隶书“收藏”虚影，卡片内元素统一暖色系。
- **回收站**：被销毁的卡片可在设置页回收站恢复。

### 双端同步

- **局域网同步**：NSD + UDP 发现，支持热点与双 Wi-Fi 绑定，同网自动同步与手动同步。
- **同步范围**：复习状态、收藏、回收站、考试安排、已看次数与阅读进度。
- **OneDrive 同步**：可选的云端同步通道。
- **同步页面**：固定展示连接状态与倒序分色日志，书架页刷新按钮可显示同网失败 / 异网状态指示。

### 内容包与关于

- **内容包**：支持导入内容包并校验版本，导入后刷新卡片与脑图数据。
- **关于页**：应用图标、版本信息、更新记录与版权声明分段展示。
- **更新记录**：优先从 GitHub Releases 拉取并解析 Release 正文，离线时回退到内置日志。

---

## 快速开始

### 环境

- **JDK 17+**（构建使用 JDK 21）
- **Android SDK 36**（compileSdk / targetSdk 36，minSdk 26）
- Android 设备或模拟器（Android 8.0 及以上）

### 构建与安装

```powershell
$env:JAVA_HOME = "<你的 JDK 路径>"
$env:ANDROID_HOME = "<你的 Android SDK 路径>"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

.\gradlew.bat assembleRelease --console=plain
adb install -r app\build\outputs\apk\release\flashbook-<版本号>.apk
```

Release 包当前使用 debug 签名，便于本地安装测试；正式分发前请替换为自己的签名配置。

### 发布与更新日志

应用内“关于 → 更新记录”会请求 GitHub Releases API（仓库配置在 `app/src/main/java/com/flashcard/app/ui/GitHubReleases.kt`）：

- Release tag 建议使用 `vX.Y` 形式；
- Release 正文使用 Markdown 标题（`## 分类`）与列表（`- 条目`）编写，应用会自动解析为更新条目；
- 无网络或仓库暂无 Release 时，回退到内置的 `AppChangelog`。

---

## 项目结构

```text
flashcard-android/
├─ app/
│  ├─ build.gradle.kts
│  └─ src/main/
│     ├─ assets/                     # 教材 Markdown、卡片、概念、关系与内容清单
│     ├─ java/com/flashcard/app/
│     │  ├─ MainActivity.kt
│     │  ├─ core/
│     │  │  ├─ AppKernel.kt          # 数据库、内容、同步与复习仓库入口
│     │  │  ├─ db/                   # SQLite 建表与 DAO
│     │  │  ├─ fsrs/                 # FSRS-6 纯算法实现
│     │  │  ├─ review/               # 调度、队列规划与复习仓库
│     │  │  ├─ content/              # 内容包导入与内容存储
│     │  │  └─ sync/                 # 局域网 / OneDrive 同步与合并
│     │  ├─ model/                   # 书籍、卡片、概念、考试安排等模型
│     │  └─ ui/                      # Compose 页面与组件
│     └─ res/                        # 图标、启动图标、字体子集与多语言资源
└─ docs/screenshots/                 # README 展示截图
```

---

## 工作原理

- **复习调度**：`ReviewRepository` 从 SQLite 读取卡片状态，经 `ReviewQueuePlanner` 生成今日队列，评分时由 `ReviewScheduler` + `FsrsEngine` 计算下一次到期时间并写入 `review_logs`。
- **阅读分页**：`ReaderScreen` 在后台用 `TextMeasurer` 将 Markdown 块切分为页面，支持分页与滚动两种排版，并记录锚点与进度。
- **知识网络**：`concepts.json` 与 `relations.json` 定义概念及关系，卡片按概念 id 关联到 `MultiLevelConceptCard` / `LayersStructureCard`，脑图与浮层复用同一份数据。
- **收藏手势**：`CarouselStage` 统一处理左右抛掷、上滑销毁与下滑收藏；收藏页通过 `paperTint` 与 `LocalCardAccent` 切换为暖色视觉。
- **双端同步**：`SyncEngine` 生成设备快照，`SyncMerge` 按 UUID 与时间戳合并；局域网通过 NSD/UDP 发现，并在同步时绑定到与对端同网段的网络接口。
- **更新记录**：`GitHubRepo.fetchReleases()` 请求 Releases API，`parseReleaseBody()` 将 Markdown 转为分类条目，失败时使用内置日志。

---

## 数据与隐私

- 复习记录、阅读进度、收藏、回收站、设置均保存在本机 SQLite 与 `app_meta` 中。
- 应用不包含遥测或统计 SDK；网络访问仅用于局域网同步、OneDrive 同步与拉取 GitHub Releases。
- 局域网同步只在双方处于同一可互通网络时工作；校园网等开启客户端隔离的网络无法互相发现。
- 卸载应用会清除本地数据库；需要保留数据时请先使用同步功能备份。

---

## 开发与测试

```powershell
# 运行 JVM 单元测试（FSRS、调度、队列、同步合并）
.\gradlew.bat testDebugUnitTest --console=plain

# 构建 Release
.\gradlew.bat assembleRelease --console=plain
```

日常改动建议在真机或模拟器上验证以下场景：

1. 书架页三页小组件上下滑动与点击进入收藏；
2. 卡片页翻面、评分、长按收藏 / 销毁 / 抛掷手势；
3. 收藏回廊的目录、切换书籍与取消收藏；
4. 局域网同步（热点或同一 Wi-Fi）与数据同步页日志；
5. 关于页更新记录拉取与版权声明页入口。

---

## 已知限制

- 目前仅提供 Android 客户端，没有桌面版或 iOS 版。
- 局域网同步依赖同一可互通网络；校园网客户端隔离、部分公共 Wi-Fi 下无法发现对端。
- 应用内置的教材与卡片内容仅用于学习研究，教材文字与图片版权归原出版方所有。
- Release 包目前使用 debug 签名，不适合直接用于正式分发。
- 隶书字形子集仅包含“收藏”等少量装饰文字，不适用于其他文本。
- 开源协议尚未确定，仓库暂未附带 LICENSE 文件。

---

## 参与贡献

欢迎 Issue 和 PR。提交前请尽量做到：

1. 一个 PR 只做一件事；
2. 说明改动动机、验证方式和影响范围；
3. 涉及 UI 的改动附上截图；
4. 不提交密钥、签名文件、构建产物和大体积素材。

---

## 许可证

开源协议尚未确定，仓库暂未附带 `LICENSE` 文件。在协议确定前，默认保留所有权利；第三方组件遵循各自许可证。

---

## 第三方组件

| 组件 | 说明 | 许可证 |
|---|---|---|
| [Kotlin](https://kotlinlang.org/) | 开发语言 | Apache-2.0 |
| [AndroidX / Jetpack Compose](https://developer.android.com/jetpack/compose) | UI 与基础组件 | Apache-2.0 |
| [Material3](https://m3.material.io/) | 组件与动效 | Apache-2.0 |
| [IconPark](https://github.com/bytedance/IconPark) | 界面图标 | Apache-2.0 |
| FSRS-6 | 间隔重复调度算法实现 | 算法公开，具体许可待确认 |
| 隶书字形子集 | 界面“收藏”装饰文字 | 待确认 |

---

<p align="center">
  <sub>纸牌书 · FlashBook — 把教材读成自己的知识卡片。</sub>
</p>
