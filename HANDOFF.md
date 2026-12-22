# 闪卡复习 App 交接文档

> 交接时间：2026-12-22  
> 当前阶段：**内核第一阶段已完成：SQLite 存储 + FSRS-6 调度 + 队列驱动复习；概念网络、大模型、局域网同步待接入。**  
> 工程目录：`E:\code\book\flashcard-android`  
> 包名：`com.flashcard.app`  
> Git：已初始化（`main` 分支），基线提交 `a906db0`

---

## 1. 当前进度总览

### 1.1 已完成并验证

- **复习主场景（卡片模式，队列驱动）**
  - 30 张试点卡（《思想政治教育方法论》专项），数据在 `assets/cards.json`，首次启动同步进 SQLite `cards` 表。
  - 9 种轮转样式，默认 `02 封面流`（`COVERFLOW`），可在设置页切换并持久化到 `app_meta`。
  - 顶栏：左侧直接是书名（点击弹出书籍列表快速切换，带封面色块与对勾）、右侧书架/设置按钮；已移除自动演示按钮与左侧按钮。
  - 卡片点击翻转；底部毛玻璃/半透明三按钮：认识=Good / 模糊=Hard / 忘记了=Again。
  - 设置页：全屏从右推入，常见 App 设置页结构（分组卡片：学习统计 / 复习：轮转样式·每日新卡上限·目标保留率 / 关于），轮转样式为二级子页列表选择。
  - 按 `book_id` 区分卡组：当前仅《思想政治教育方法论》有卡片，其余书显示“暂无卡片”空状态页；切换书籍会持久化到 `app_meta.ui.current_book_id`。
  - **今日队列**：到期 Learning/Relearning → 到期 Review → 新卡（每日上限 20）；评分后写 `review_logs` + 更新 `card_states` 并推进下一张。
  - 队列耗尽时：若有 10 分钟内到期的学习卡显示“记忆巩固中”倒计时页（可点“立即复习”提前）；否则显示“今日复习完成”页。
  - 设置统计改为数据库查询：今日复习=当天去重卡片数；已掌握=Review 状态且 FSRS 间隔 ≥ 21 天。
  - 卡片底部出处（如 `p.170—171`）点击可打开对应 Markdown 书籍并跳到对应锚点，锚点内容金色高亮闪烁。
- **书架页**
  - **顶部学习进度区块**：替换原用户名/阅读记录卡片，复用设置页的“学习进度”（本轮掌握度 + 进度条 + 已掌握/今日复习），区块右侧为设置入口（仅齿轮图标按钮，无文字），点击打开全屏设置页。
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

- **内核已完成（阶段一）**：
  - SQLite（框架 `SQLiteOpenHelper`，零新依赖）：`cards / card_states / review_logs / reading_progress / app_meta`。
  - FSRS-6 纯 Kotlin 引擎（`core/fsrs/Fsrs.kt`，21 个官方默认权重，保留率 0.9，fuzz）+ 混合学习步骤（Again→10 分钟后重现）。
  - 首次启动把旧 `SharedPreferences`（阅读进度、轮转模式、书架模式、阅读器偏好）迁移进 SQLite，旧文件保留；`reading_progress_v1` / `reader_prefs_v1` / `flashcard_prefs` 不再读写。
  - 复习日志只追加、UUID 主键、带 `device_id`，为后续局域网同步预留。
- **尚未接入**：概念网络（`cards.links_json` 列已预留）、大模型/RAG、局域网双端同步。
- 卡片目前只有《思想政治教育方法论》一个 deck（30 张）；其余三本书在卡片模式点击会提示暂无卡片。
- 仿真翻页为自研滚筒卷页实现，后续可按效果继续打磨或评估集成 PTQFlipper。
- 自动化测试目前是 JVM 单测（20 条：FSRS、调度、队列规划），DAO 迁移逻辑靠模拟器实测。
- Git 仓库只初始化在 `flashcard-android`；`E:\code\book` 根目录（PDF、OCR 缓存、`.venv_ocr`）未入库。
- 模拟器已重置为干净复习状态（阅读进度保留：方法论 44%、马哲 3%），可直接测试队列。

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
│     │  ├─ core/
│     │  │  ├─ AppKernel.kt             # 内核入口：DB、迁移、device_id、卡片同步、ReviewRepository
│     │  │  ├─ fsrs/Fsrs.kt             # FSRS-6 纯算法（Rating、MemoryState、FsrsEngine）
│     │  │  ├─ review/
│     │  │  │  ├─ ReviewScheduler.kt    # 混合学习步骤调度（CardState/ReviewState/ScheduleResult）
│     │  │  │  ├─ ReviewQueuePlanner.kt # 今日队列规划（纯函数）
│     │  │  │  └─ ReviewRepository.kt   # 队列/评分/统计/等待到期查询
│     │  │  └─ db/
│     │  │     ├─ AppDatabase.kt        # SQLiteOpenHelper + 建表
│     │  │     ├─ FlashcardDao.kt       # cards/card_states/review_logs 读写
│     │  │     ├─ ReadingDao.kt         # reading_progress 读写
│     │  │     ├─ MetaDao.kt            # app_meta 键值
│     │  │     └─ PrefsMigrator.kt      # SharedPreferences → SQLite 一次性迁移
│     │  ├─ model/
│     │  │  ├─ Card.kt                  # Card + CardsRepository（assets 解析并同步 DB）
│     │  │  ├─ Book.kt                  # Book + BooksRepository + MdParser + MdLine/ParsedBook
│     │  │  └─ ReadingStore.kt          # ReadingProgress / ReaderPrefs，底层走 SQLite DAO
│     │  └─ ui/
│     │     ├─ FlashcardApp.kt          # 根 Composable、AppScreen 状态机、队列驱动评分、页面路由
│     │     ├─ Carousel.kt              # 9 种卡片轮转几何/动效 + 手势（含小队列去重）
│     │     ├─ CardFace.kt              # 卡片正反面
│     │     ├─ Components.kt            # TopBar（书名切换）、StudyProgressContent、RatingBar 等
│     │     ├─ SettingsScreen.kt        # 全屏设置页（分组卡片 + 轮转样式子页）
│     │     ├─ ReviewStatus.kt          # 今日复习完成页、记忆巩固等待页、暂无卡片页
│     │     ├─ Theme.kt                 # 全局颜色、CarouselMode、springFor、mod
│     │     ├─ ShelfScreen.kt           # 书架页、学习进度+设置入口、3D 书架轮转、网格、搜索、ShelfOpenMode
│     │     ├─ ReaderScreen.kt          # 阅读器主体（分页/滚动、面板、翻页、搜索、进度）
│     │     ├─ MdPagination.kt          # 分页算法 buildScrollBook/paginateBook 及数据结构
│     │     └─ ReaderTheme.kt           # 纸张主题、PageTurnStyle、ReaderFont、排版、纸纹背景
│     └─ test/java/com/flashcard/app/core/
│        ├─ fsrs/FsrsTest.kt            # FSRS-6 公式单测（8 条）
│        └─ review/
│           ├─ ReviewSchedulerTest.kt   # 调度/学习步骤/fuzz 单测（7 条）
│           └─ ReviewQueuePlannerTest.kt # 队列规划单测（5 条）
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
- `cards.json` 字段：顶层 `deck/book/bookId/cards`；卡片 `id/title/content/prompt/analysis/kind/chapter/page/source`（可选 `links` 数组，解析后存 `cards.links_json`）。
- 持久化（SQLite `flashcard.db`，v1）：
  - `cards`：卡片内容（启动时按 assets 覆盖同步，`links_json` 为概念网络预留）。
  - `card_states`：FSRS 状态（`state` 0=New/1=Learning/2=Review/3=Relearning、`stability`、`difficulty`、`due`、`last_review`、`reps`、`lapses`、`step`）。
  - `review_logs`：只追加日志（UUID 主键、`rating`、前后状态、`review_at`、`elapsed_ms`、`device_id`）。
  - `reading_progress`：`book_id` 主键 + `anchor/block_index/percent/seconds/updated_at`。
  - `app_meta`：键值；`ui.carousel_mode`、`ui.shelf_open_mode`、`ui.current_book_id`、`reader.themeId/dayThemeId/fontSize/lineSpacing/fontFamilyId/pageTurnId`、`device_id`、`prefs_migrated`。
- 旧 SharedPreferences（`flashcard_prefs` / `reader_prefs_v1` / `reading_progress_v1`）只在首次启动迁移时读取，之后不再写入。

### 3.2 关键实现注意点

- **页面路由**：单 Activity，`AppScreen` sealed interface（`Review / Shelf / Reader(bookId, anchor, pageLabel)`）；Review 常驻底层，Shelf/Reader 作为 Box 后绘制覆盖；`readerReturn` 记录 Reader 返回目标，`reviewReturn` 记录从书架进入卡片场景后的返回目标；`BackHandler` 统一处理。
- **分页**：`ReaderScreen` 通过 `LaunchedEffect` 在后台 `paginateBook`（先 `delay(50)` 让加载态渲染），`TextMeasurer` 按行切页；方法论文本 18sp/1.75 行距约 959 页（随字号变化）。
- **恢复定位**：分页模式记录 `currentBlockIndex` 再反查页；滚动模式记录 `blockIndex`/anchor，并用 `key(scrollBook) { rememberLazyListState(initialFirstVisibleItemIndex = ...) }` 确保冷启动首次布局就落在目标条目，避免先闪到开头。
- **翻页状态机**：`turnDirection(+1/-1)`、`turnProgress: Animatable<Float>`、`turning/draggingTurn/turnProgressOverride`；手势在 `awaitEachGesture` 内不能直接做 restricted suspension（`snapTo/animateTo`），松手后用 `scope.launch` 执行动画；每个 `BookPageView` 必须自带不透明 `PaperBackground`，否则翻页时两页文字重影。
- **滚动阅读**：`buildScrollBook` 从 `ParsedBook` 非空行构建，`LazyColumn` 视口通过 `padding(top = statusTop + 62dp, bottom = navBottom + 142dp)` 限制在顶/底栏之间，内容不压到状态栏/工具栏；`snapshotFlow { firstVisibleItemIndex }` 同步 `currentBlockIndex`。
- **阅读器系统栏**：进入 Reader 时将状态栏/导航栏图标设为浅色，离开恢复深色。
- **书架模式**：`ShelfOpenMode` 枚举（`READ/CARDS`）在 `ShelfScreen.kt`；切换按钮只在**书架页左上角**（卡片页顶栏左侧按钮已删除），状态持久化 key `app_meta.ui.shelf_open_mode`。卡片模式下点击有卡片的书进入 Review 并调用 `startSession(bookId)`，无卡片的书 Toast。
- **设置入口**：卡片页顶栏右侧齿轮与书架页学习进度区块右侧“设置”入口都可打开全屏设置页；设置页在 FlashcardApp 最顶层渲染，可覆盖书架/阅读器；返回键在设置子页先退子页，否则关闭设置页。
- **书籍切换与多书隔离**：`ReviewRepository` 的 `stats/masteredIds/buildQueue/nextWaitingDue` 均按 `bookId` 过滤（`FlashcardDao.loadStates(bookId)` 等）；`FlashcardApp` 按 `cards.bookId` 过滤当前书卡片，切换书籍时重建队列与统计。
- **队列驱动复习**：`FlashcardApp` 持有 `queueIds`（有序卡 id）与 `position`；评分后从队列移除当前卡并 `snapTo` 到同下标（末尾则回 0）；队列空时 `buildQueue()` 再查一次，仍空则看 `nextWaitingDue()` 决定等待页或完成页；`includeEarlyLearning=true` 用于“立即复习”。
- **FSRS 接入点**：`ReviewScheduler.schedule()` 纯函数；New+Good 间隔=2 天、New+Hard=1 天、New+Again→Learning 10 分钟；Learning/Relearning+Hard/Good→Review；Review+Again→Relearning 且 `lapses+1`。
- **小队列轮转**：`CarouselStage` 对 `k in -4..4` 命中的同一 idx 去重（保留偏移最小者），否则队列只剩 1–2 张时同卡会重复绘制；`FlashcardApp` 在队列为空时不渲染 Carousel/RatingBar。
- **测试**：`gradle --no-daemon :app:testDebugUnitTest`（首次联网拉取 JUnit 4.13.2，之后可离线）；主流程构建仍可 `--offline`。
- **字体与排版规范**：`Theme.kt` 定义统一字体族 `AppFont`（系统无衬线）与文本层级 token：`TextDisplay`(40sp 关键数字)、`TextPageTitle`(21sp 标题)、`TextHeading`(17sp)、`TextTitle`(15sp)、`TextBody`(14.5sp)、`TextBodySmall`(13sp)、`TextCaption`(12sp 辅助)、`TextOverline`(11.5sp 分组标签)、`TextButton`(15sp)；文字色阶 `Ink #111827 / Ink2 #4B5563 / Muted #7B8697 / ContentInk #374151`。新增界面文字优先复用这些 token，避免再写零散的 10.5/13.5/14.5sp。

---

## 4. 下一步建议（按用户已规划方向）

1. **概念网络**：在 `cards.json` 每张卡手工加 `links`（目标卡 id + 关系标签），同步进 SQLite `concept_links` 或复用 `links_json`；卡片详情/背面展示子概念并跳转卡片；可借鉴 `E:\code\ccp-spark-calendar\tools` 的数据治理模式——事实源 + 校验脚本（悬空 id/重复边/环检测）、候选边“启发式提名 + 模型预筛 + 引文程序验伪 + 人工终审”、相关推荐加权公式（标签 + TF-IDF 余弦 + 边）、力导向图聚焦脉络。
2. **大模型接入**：统一 OpenAI 兼容客户端（在线 API / 局域网本地 Ollama 均可）；基于教材 md 分块 RAG，回答附 `p.N` + `bNNNNN` 出处。
3. **局域网双端同步**：手机 + 手机/平板对称互起服务；`review_logs` 按 UUID 去重合并，`card_states`/进度/设置按 `updated_at + device_id` 合并。
4. **继续工程化**：补 MdParser/MdPagination 单测；按需评估 DAO 仪器测试；维护 HANDOFF 与 Git 提交。
