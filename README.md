# 纸牌书（FlashBook）

一款离线优先的 Android 教材阅读与闪卡复习工具：把本地 Markdown 教材和基于 FSRS-6 的闪卡复习结合在一起，支持概念知识网络、收藏回廊、书架小组件与局域网/OneDrive 双端同步。

## 功能特性

- **本地阅读器**：Markdown 分页排版，支持仿真/覆盖/滚动翻页、字体与纸张主题、目录、搜索与进度记忆。
- **闪卡复习**：SQLite 存储 + FSRS-6 调度 + 队列驱动复习；多种轮转样式、翻面与评分，按书隔离。
- **概念知识网络**：多层次概念卡、知识结构卡、概念脑图、知识节点浮层、卡片挖空与全局搜索。
- **收藏回廊**：长按卡片下滑收藏/取消收藏、上滑销毁并支持撤回与回收站；收藏页独立轮播，带暖玫色背景、丝带与金色隶书“收藏”虚影。
- **书架与小组件**：学习进度 / 考试时间 / 收藏入口三页堆叠小组件，考试安排编辑，手动同步状态指示。
- **双端同步**：局域网 NSD + UDP 发现与同步（支持热点与双 Wi-Fi 绑定），以及 OneDrive 同步。
- **内容包**：支持导入内容包更新教材、卡片与概念数据。
- **关于与更新记录**：关于页展示版本信息、版权与第三方组件；更新记录优先从 GitHub Releases 拉取，离线时回退到内置日志。

## 技术栈

- Kotlin + Jetpack Compose（BOM 2025.08.00）+ Material3
- 单模块 Android 应用：`applicationId = com.flashcard.app`
- minSdk 26 / targetSdk 36 / compileSdk 36
- SQLite（`SQLiteOpenHelper`）与零额外依赖的 FSRS-6 实现

## 构建

需要 JDK 17+ 与 Android SDK 36：

```powershell
$env:JAVA_HOME = "<你的 JDK 路径>"
$env:ANDROID_HOME = "<你的 Android SDK 路径>"
.\gradlew.bat assembleRelease --console=plain
```

产物位于 `app/build/outputs/apk/release/flashbook-<版本号>.apk`。

## 目录结构

```
app/src/main/
├─ assets/                 # 教材 Markdown、卡片、概念与关系数据、内容清单
├─ java/com/flashcard/app/
│  ├─ core/                # 数据库、FSRS、复习仓库、内容包、同步
│  ├─ model/               # 书籍、卡片、概念、考试安排等模型
│  └─ ui/                  # 书架、阅读器、卡片、收藏、小组件、设置等 Compose 页面
└─ res/                    # 图标、启动图标、字体子集与多语言资源
```

## 更新记录与 GitHub Releases

- 应用内“关于 → 更新记录”优先请求 GitHub Releases API，自动解析 Release 正文中的 Markdown 标题与列表作为更新条目。
- 仓库地址配置在 `app/src/main/java/com/flashcard/app/ui/GitHubReleases.kt`，发布前请确认 `OWNER` / `NAME` 与实际仓库一致。
- 发布 Release 时建议使用 `vX.Y` 形式的 tag，正文按 `## 分类` + `- 条目` 编写即可被应用解析；无网络或仓库暂无 Release 时使用内置日志兜底。

## 开源协议

开源协议尚未确定，仓库暂不附带任何 LICENSE 文件。

## 第三方组件

- Kotlin / AndroidX / Jetpack Compose / Material3
- IconPark（Apache-2.0）
- FSRS-6 算法实现
- 隶书字形子集（仅用于界面“收藏”装饰文字）
