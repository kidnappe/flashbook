# 闪卡复习 App 交接文档

> 交接时间：2026-12-22  
> 当前阶段：**纯前端（Kotlin + Jetpack Compose）已完成可运行版本；内核（FSRS、SQLite、概念网络、大模型、局域网同步）尚未接入。**  
> 工程目录：`E:\code\book\flashcard-android`  
> 包名：`com.flashcard.app`

---

## 1. 当前进度总览

### 1.1 已完成并验证

- **复习主场景（卡片模式）**
  - 30 张试点卡（《思想政治教育方法论》专项），数据在 `assets/cards.json`。
  - 9 种轮转样式，默认 `02 封面流`（`COVERFLOW`），可在设置页切换并持久化。
  - 卡片点击翻转；自动演示开关；底部毛玻璃/半透明三按钮：认识 / 模糊 / 忘记了。
  - 卡片底部出处（如 `p.170—171`）点击可打开对应 Markdown 书籍并跳到对应锚点，锚点内容金色高亮闪烁。
- **书架页**
  - 顶部个人统计卡：已购、在读、笔记、阅读时长；统计来自阅读进度存储。
  - 上半部分 3D 书架轮转（参考 Wenku8_Flutter `awake_wave` 动效），下半部分书籍网格。
  - 支持搜索、刷新、阅读进度百分比展示。
  - **左上角新增模式切换按钮**：阅读模式 ↔ 卡片模式，只切换按钮图标与点击书本后的去向，书架布局不变，选择持久化到 `shelf_open_mode`。
    - 阅读模式图标：IconPark `book-open`（`ic_ip_book_open.xml`）。
    - 卡片模式图标：按参考图新绘制的三张扇形叠放卡片（`ic_mode_cards.xml`）。
    - 阅读模式点击书本 → Markdown 阅读器。
    - 卡片模式点击《思想政治教育方法论》→ 闪卡复习场景，返回键回到书架；其余三本书暂无试点卡片，点击会 Toast 提示“暂无卡片”。
- **本地 Markdown 阅读器**
  - 4 本本地书籍：`assets/books.json` + `assets/books/*.md`。
  - 基于 `TextMeasurer` 的精确分页；字号、行距、字体变化后重新分页并保持当前内容位置。
  - 四种纸张背景主题：羊皮纸 / 护眼绿 / 纯白 / 夜间，程序化纸纹 `PaperBackground`。
  - 底栏“日夜”一键切换：日间图标太阳、夜间图标月亮，记住上一次日间主题 `dayThemeId`；移除旧亮度滑块/遮罩。
  - 字体面板：字号 小/大、字体（默认/宋体/楷体）、排版（紧凑/标准/宽松）、背景色圆点 + 更多。
  - 更多面板：书籍封面信息、翻页方式（仿真/覆盖/滚动）、阅读进度、字体与排版入口。
  - 目录：左侧全高抽屉，自动定位当前章节并高亮，条目右侧显示页码。
  - 三种翻页/阅读方式：
    - **仿真翻页**：自研 Compose 滚筒卷页（裁剪、圆柱明暗渐变、高光、投影、下层页面透出），参考过 PTQFlipper / android-pagecurl / react-native-pagecurl 的思路，未引入其依赖。
    - **覆盖翻页**：水平覆盖滑动。
    - **滚动阅读**：`LazyColumn` 连续纵向卷轴式阅读。
  - 交互：点击左右区域翻页、中部显隐顶栏/底栏、水平拖动跟手翻页；滚动模式连续上下滑动。
  - 搜索：书内关键词搜索并跳转。
  - 章节：上一章 / 下一章、底部进度滑块。
  - 进度：每本书记录锚点、块索引、百分比、阅读秒数、更新时间；返回书架显示已读百分比、在读数量、累计阅读时长。
  - 图标：统一使用 `E:\code\code tools\IconPark` 生成的 vector drawable（`ic_ip_*.xml`），另有少量自绘图标（`ic_mode_cards.xml`）。

### 1.2 已验证的场景

- 离线 Gradle 构建 APK 成功，adb 安装到模拟器 `emulator-5554`（1080×2400，density≈2.625）。
- 书架阅读模式 / 卡片模式切换及点击书本跳转；卡片场景返回书架。
- 阅读器：锚点跳转 + 高亮、目录抽屉、字体/更多面板、日夜切换、滚动阅读连续滚动与冷启动锚点定位、仿真翻页拖动中间帧、进度保存与恢复。
- 卡片主场景：轮转、翻面、三按钮评分、设置面板。

### 1.3 已知说明 / 待办

- **尚未接入内核**：无 FSRS 调度、无 SQLite、无概念网络/子概念跳转、无大模型、无局域网双端同步。
- 卡片目前只有《思想政治教育方法论》一个 deck（30 张）；其余三本书在卡片模式点击会提示暂无卡片。
- 阅读进度/设置目前用 `SharedPreferences` 存 JSON，不是数据库。
- 仿真翻页为自研滚筒卷页实现，后续可按效果继续打磨或评估集成 PTQFlipper。
- 无自动化测试、无 Git 仓库（`flashcard-android` 与 `E:\code\book` 均未初始化 git）。
- 模拟器 SharedPreferences 中留有测试状态（如某本书读到约 44%、书架为卡片模式）；要干净演示可 `adb shell pm clear com.flashcard.app`。

---

## 2. 运行 / 构建 / 调试

### 2.1 工具链版本

| 项 | 值 |
|---|---|
| 语言 | Kotlin 2.2.20 |
| UI | Jetpack Compose（BOM `2025.08.00`）+ Material3 |
| AGP | 8.13.0 |
| Gradle | 8.14.3 |
| JDK | 21（构建 JVM 目标 17） |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |
| 模块 | 单模块 `:app` |

### 2.2 构建环境

本机依赖的固定路径：

- JDK：`E:\code\code tools\jdk-21.0.12.1+1`
- Android SDK：`E:\code\code tools\android-sdk`
- Gradle 用户目录：`C:\Users\20372\.gradle`
- Gradle 可执行：`C:\Users\20372\.gradle\wrapper\dists\gradle-8.14.3-bin\cv11ve7ro1n3o1j4so8xd9n66\gradle-8.14.3\bin\gradle.bat`
- adb：`E:\code\code tools\platform-tools\adb.exe`
- 模拟器：`emulator-5554`，分辨率 1080×2400，约 411dp 宽、density≈2.625
- scrcpy 镜像窗口（如需触摸交互）：来自 code tools，窗口标题“闪卡复习”

### 2.3 常用命令（PowerShell）

```powershell
$env:JAVA_HOME="E:\code\code tools\jdk-21.0.12.1+1"
$env:ANDROID_HOME="E:\code\code tools\android-sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
$env:GRADLE_USER_HOME="C:\Users\20372\.gradle"
Set-Location "E:\code\book\flashcard-android"

# 离线构建 Debug APK
& "C:\Users\20372\.gradle\wrapper\dists\gradle-8.14.3-bin\cv11ve7ro1n3o1j4so8xd9n66\gradle-8.14.3\bin\gradle.bat" `
  --no-daemon :app:assembleDebug --offline --console=plain

# 安装并启动
$adb="E:\code\code tools\platform-tools\adb.exe"
& $adb install -r "app\build\outputs\apk\debug\app-debug.apk"
& $adb shell am force-stop com.flashcard.app
& $adb shell am start -n com.flashcard.app/.MainActivity
```

> 说明：构建为离线模式，所有依赖需已在本地 Gradle 缓存中。

### 2.4 关键界面坐标参考（1080×2400）

- 主界面顶栏：书架图标 ≈ (862,143)，设置 ≈ (951,141)
- 卡片出处页脚 ≈ (540,1785)（不同卡片封面高度略有差异）
- 阅读器底栏：目录 ≈ (141,2285)、字体 ≈ (403,2285)、日夜 ≈ (663,2285)、更多 ≈ (925,2285)
- 书架页：左上角模式按钮 ≈ (87,138)，刷新 ≈ (196,138)，搜索 ≈ (1000,138)，第一本网格书 ≈ (179,1550)，轮转中心书 ≈ (540,900)
- 阅读器“更多”面板翻页方式 pills：仿真 ≈ (700,1975)、覆盖 ≈ (850,1975)、滚动 ≈ (981,1975)
- 操作前建议先截图确认布局或滚动位置。

---

## 3. 代码结构

```
flashcard-android/
├─ build.gradle.kts / settings.gradle.kts / gradle.properties
├─ app/
│  ├─ build.gradle.kts
│  └─ src/main/
│     ├─ AndroidManifest.xml
│     ├─ assets/
│     │  ├─ cards.json                  # 30 张试点卡（book: 思想政治教育方法论第三版，deck: 试点）
│     │  ├─ books.json                  # 4 本书元数据
│     │  └─ books/*.md                  # 4 本带页码/锚点标记的 Markdown
│     ├─ java/com/flashcard/app/
│     │  ├─ MainActivity.kt
│     │  ├─ model/
│     │  │  ├─ Card.kt                  # Card + CardsRepository（JSONObject 读 cards.json）
│     │  │  ├─ Book.kt                  # Book + BooksRepository + MdParser + MdLine/ParsedBook
│     │  │  └─ ReadingStore.kt          # ReadingProgress / ReaderPrefs 及 SharedPreferences 读写
│     │  └─ ui/
│     │     ├─ FlashcardApp.kt          # 根 Composable、AppScreen 状态机、模式切换、页面路由
│     │     ├─ Carousel.kt              # 9 种卡片轮转几何/动效 + 手势
│     │     ├─ CardFace.kt              # 卡片正反面
│     │     ├─ Components.kt            # TopBar、RatingBar、SettingsSheet 等组件
│     │     ├─ Theme.kt                 # 全局颜色、CarouselMode、springFor、mod
│     │     ├─ ShelfScreen.kt           # 书架页、3D 书架轮转、网格、搜索、ShelfOpenMode
│     │     ├─ ReaderScreen.kt          # 阅读器主体（分页/滚动、面板、翻页、搜索、进度）
│     │     ├─ MdPagination.kt          # 分页算法 buildScrollBook/paginateBook 及数据结构
│     │     └─ ReaderTheme.kt           # 纸张主题、PageTurnStyle、ReaderFont、排版、纸纹背景
│     └─ res/
│        ├─ drawable/ic_ip_*.xml        # IconPark 生成图标（19 个）
│        ├─ drawable/ic_mode_cards.xml  # 自绘卡片模式图标
│        ├─ values/                     # 主题/字符串等
│        └─ mipmap-*/                   # 启动图标
```

Kotlin 源码统计（2026-12-22）：13 个 `.kt` 文件，约 5,572 行；无 Java/C/C++/JS/Dart 源码；无 XML 布局（纯 Compose）。

### 3.1 关键数据格式

- Markdown 标记：
  - `<!--p.170-->`：页码标记；`Book.printedPage(mdPage)` 按 `pageOffset` 换算教材页码（《思想政治教育方法论》`pageOffset=11`）。
  - `<!--b01244-->`：锚点标记，归属其后的块。
- `books.json` 字段：`id/title/subtitle/author/asset/pages/pageOffset/coverStart/coverEnd/coverText/format`。
- `cards.json` 字段：顶层 `deck/book/cards`；卡片 `id/title/content/prompt/analysis/kind/chapter/page/source`。
- 持久化 Key：
  - `flashcard_prefs`：`carousel_mode`、`shelf_open_mode`。
  - `reader_prefs_v1`：`themeId`、`dayThemeId`、`fontSize`、`lineSpacing`、`fontFamilyId`、`pageTurnId`（旧的 `brightness` 已废弃并忽略）。
  - `reading_progress_v1`：按 `bookId` 存 JSON：`anchor/blockIndex/percent/seconds/updatedAt`。

### 3.2 关键实现注意点

- **页面路由**：单 Activity，`AppScreen` sealed interface（`Review / Shelf / Reader(bookId, anchor, pageLabel)`）；Review 常驻底层，Shelf/Reader 作为 Box 后绘制覆盖；`readerReturn` 记录 Reader 返回目标，`reviewReturn` 记录从书架进入卡片场景后的返回目标；`BackHandler` 统一处理。
- **分页**：`ReaderScreen` 通过 `LaunchedEffect` 在后台 `paginateBook`（先 `delay(50)` 让加载态渲染），`TextMeasurer` 按行切页；方法论文本 18sp/1.75 行距约 959 页（随字号变化）。
- **恢复定位**：分页模式记录 `currentBlockIndex` 再反查页；滚动模式记录 `blockIndex`/anchor，并用 `key(scrollBook) { rememberLazyListState(initialFirstVisibleItemIndex = ...) }` 确保冷启动首次布局就落在目标条目，避免先闪到开头。
- **翻页状态机**：`turnDirection(+1/-1)`、`turnProgress: Animatable<Float>`、`turning/draggingTurn/turnProgressOverride`；手势在 `awaitEachGesture` 内不能直接做 restricted suspension（`snapTo/animateTo`），松手后用 `scope.launch` 执行动画；每个 `BookPageView` 必须自带不透明 `PaperBackground`，否则翻页时两页文字重影。
- **滚动阅读**：`buildScrollBook` 从 `ParsedBook` 非空行构建，`LazyColumn` 视口通过 `padding(top = statusTop + 62dp, bottom = navBottom + 142dp)` 限制在顶/底栏之间，内容不压到状态栏/工具栏；`snapshotFlow { firstVisibleItemIndex }` 同步 `currentBlockIndex`。
- **阅读器系统栏**：进入 Reader 时将状态栏/导航栏图标设为浅色，离开恢复深色。
- **书架模式**：`ShelfOpenMode` 枚举（`READ/CARDS`）存在 `ShelfScreen.kt`，持久化 key `shelf_open_mode`；卡片模式仅 `book.id == methodologyBook?.id` 时进入 Review，其他书 Toast。

---

## 4. 下一步建议（按用户已规划方向）

1. **接入内核**：优先 Kotlin 实现 FSRS 调度、SQLite/Room 存储卡片/复习记录/阅读进度；将当前 SharedPreferences 数据迁移。
2. **概念网络**：卡片子概念/知识点关联与跨卡跳转；书本 md 页码锚点与卡片双向链接。
3. **大模型接入**：在线模型问答 + 本地 RAG（基于教材 md）。
4. **局域网双端同步**：手机 + 手机/平板，同一局域网内同步复习进度与设置。
5. **工程化**：初始化 Git、补关键单元测试（MdParser/MdPagination/ReadingStore/FSRS）、清理模拟器测试数据前先导出验证。
