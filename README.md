<p align="center">
  <img src="docs/screenshots/app-icon.png" width="96" alt="纸牌书图标" />
</p>

<h1 align="center">纸牌书 · FlashBook</h1>

<p align="center"><strong>把教材读成自己的知识卡片。</strong></p>

<p align="center">离线优先 · 本地教材 · FSRS-6 闪卡 · 概念脑图 · PDF 定位 · 笔迹标注</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-JVM-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Compose-Material%203-4285F4?style=flat-square&logo=android&logoColor=white" alt="Compose" />
  <img src="https://img.shields.io/badge/version-2.2-D6542E?style=flat-square" alt="2.2" />
  <img src="https://img.shields.io/badge/FSRS-6-2F6A4F?style=flat-square" alt="FSRS-6" />
  <img src="https://img.shields.io/badge/offline-first-5B4B8A?style=flat-square" alt="offline-first" />
</p>

<p align="center">
  <a href="#功能">功能</a> ·
  <a href="#内容包">内容包</a> ·
  <a href="#制作内容包">制作内容包</a> ·
  <a href="#快速开始">快速开始</a> ·
  <a href="#项目结构">项目结构</a> ·
  <a href="#数据与隐私">数据与隐私</a> ·
  <a href="#开发与测试">开发与测试</a>
</p>

<p align="center">
  <img src="docs/screenshots/shelf.png" alt="书架页与收藏小组件" width="30%" />
  <img src="docs/screenshots/favorite.png" alt="收藏回廊" width="30%" />
  <img src="docs/screenshots/about.png" alt="关于页与更新记录" width="30%" />
</p>

纸牌书是一个本地 Android 教材学习应用：把教材 Markdown、PDF、卡片、概念网络、习题与考试范围打包成可版本化的内容包，围绕「读教材 → 抽概念 → 制卡 → 复习 → 标注 → 同步」提供一体化学习体验。

---

## 目录

- [功能](#功能)
- [内容包](#内容包)
- [制作内容包](#制作内容包)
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

### 教材阅读与 PDF

- **Markdown 教材**：按章节与页码组织，支持目录、书内搜索、锚点跳转与阅读进度记忆。
- **精确分页**：基于 `TextMeasurer` 的分页排版，字号、行距、字体变化后保持阅读位置。
- **翻页与纸张**：仿真 / 覆盖 / 滚动三种翻页方式，多套纸张背景与阅读主题。
- **PDF 阅读**：社会学教材内置 PDF 与文段定位索引；卡片、概念和搜索结果可跳转到对应文段并闪烁高亮。
- **PDF 手势**：双指缩放（1x–4x）、放大后单指平移、翻页自动复位；阅读模式顶部 `PDF` 按钮可切换教材 / PDF，开关与页码持久化。

### 闪卡复习

- **FSRS-6 调度**：纯 Kotlin 实现，支持每日新卡上限、目标保留率与学习步骤。
- **队列规划**：到期复习 → 交易中的学习卡 → 新卡，按书隔离。
- **多种轮转样式**：层叠封面、侧边过冲、扇形、滚轮、立方、窥视等 6 种动画；修复新旧卡片切换时的层级跳变。
- **评分与操作**：认识 / 模糊 / 忘记了评分，翻面、挖空、展开、收藏、销毁与撤销。
- **卡片尺寸与触感**：多档卡片尺寸、震动反馈与多种卡片皮肤。

### 概念网络与考试

- **概念卡**：母概念 → 子概念 → 孙概念逐层展开，支持多层次概念卡、知识结构卡与概念脑图。
- **考试范围**：按章节/小节配置考试范围，卡片页与课后题页提供「考」筛选按钮，状态持久化。
- **考试相关**：内置考试文档入口，展示考试范围、题型分值与重点；无独立范围文件的教材按整本纳入。
- **习题系统**：课后题、客观题、学习通主观题、计算题、考点题与论述题；支持答案展示、关联卡片跳转。
- **考试文档**：每本书可携带独立的 `exam_doc.md`。

### 笔迹与文本标注

- **笔模式**：仅大屏平板启用，手机端不启用；卡片页右上角「笔」快捷开关与可拖拽工具栏。
- **笔类型**：钢笔、圆珠笔、荧光笔、橡皮擦，可调粗细与颜色；支持平板绘制、手机同步显示。
- **文本标记**：荧光、横线、圈选三种标记；选中被同一类型完全覆盖时可点击取消，混杂时补全并合并。
- **同步**：笔迹按原始图层宽高存储并等比缩放；文本标记与笔迹纳入双端同步。

### 书架、收藏与同步

- **书架**：3D 轮转书架 + 书籍网格，记录阅读进度与阅读时长，支持长按删除 / 撤销。
- **书架排序与删除**：书架排序由 App 自有 `shelf.json` 维护；长按在按压位置浮现删除/取消，至少保留一本书。
- **收藏回廊**：卡片长按收藏，独立轮转与暖色视觉，支持按书切换、取消收藏。
- **堆叠小组件**：学习进度、考试时间安排、收藏入口三页上下滑动切换。
- **局域网同步**：NSD + UDP 发现、双向配对码、事务合并；同步复习状态、收藏、回收站、考试安排、已看次数、阅读进度、笔迹与文本标记。
- **OneDrive 同步**：可选的云端同步通道。
- **内容包**：schema 3 单书目录、独立版本与哈希校验，支持整包替换、单书增量导入、单书删除。

---

## 内容包

App 内置内容包位于 `app/src/main/assets/content/`，每本书的全部资源归属独立的 `books/<bookId>/` 目录。

### 目录结构

```text
assets/content/
├─ manifest.json                         # 内容包清单（schemaVersion 3）
└─ books/
   ├─ <bookId>/
   │  ├─ meta.json                       # 书目元信息
   │  ├─ cover.json                      # 封面配置
   │  ├─ book.md                         # 教材正文（Markdown + 页码/块锚点）
   │  ├─ cards.json                      # 卡片
   │  ├─ concepts.json                   # 概念（含 examScope 等字段）
   │  ├─ relations.json                  # 概念关系边
   │  ├─ exercises.json                  # 课后题 / 学习通 / 计算题 / 考点 / 论述题
   │  ├─ exam_doc.md                     # 考试相关文档（可选）
   │  ├─ objective/
   │  │  ├─ questions.json               # 客观题题目（可选）
   │  │  └─ cards.json                   # 客观题关联卡片（可选）
   │  └─ pdf/
   │     ├─ <bookId>.pdf                 # 教材 PDF（可选）
   │     └─ <bookId>_index.json          # PDF 文段坐标索引（可选）
   └─ ...
```

当前内置书目 ID：`sociology`（社会学概论）、`marx_philosophy`（马克思主义哲学）、`marx_political_economy`（马克思主义政治经济学）、`methodology`（思想政治教育方法论）、`socialism`（中国特色社会主义）。

App 自有的书架排序偏好保存在 `app/src/main/assets/shelf.json`，不随内容包版本覆盖。

### manifest.json

```json
{
  "schemaVersion": 3,
  "contentVersion": 18,
  "generatedAt": "2026-12-31 00:00:00",
  "scope": "full",
  "bookIds": ["marx_philosophy", "marx_political_economy", "methodology", "socialism", "sociology"],
  "books": {
    "sociology": {
      "bookVersion": 3,
      "contentHash": "sha256:...",
      "files": [
        "books/sociology/book.md",
        "books/sociology/cards.json",
        "books/sociology/pdf/sociology.pdf"
      ]
    }
  },
  "files": ["books/...", "..."],
  "contentHash": "sha256:...",
  "counts": {
    "cards": 0,
    "concepts": 0,
    "relations": 0,
    "clozeBlocks": 0
  }
}
```

关键字段：

| 字段 | 说明 |
| --- | --- |
| `schemaVersion` | 内容包结构版本，当前为 `3` |
| `contentVersion` | 整包版本号，导入与内置升级时用于比较 |
| `scope` | `full` 为整包替换，`books` 为单书 / 多书增量更新 |
| `books.<id>.bookVersion` | 单书版本号，仅内容变化的书递增 |
| `books.<id>.contentHash` | 单书文件摘要，App 按书粒度判断是否需要升级 |
| `files` | 内容包内全部相对路径 |
| `contentHash` | 全包摘要（路径 + NUL + 文件字节 + LF 计算 SHA-256） |

### 导入与升级规则

- **整包导入**：`scope: "full"` 时替换本地内容，保留用户复习进度、收藏与标注（按 ID 关联）。
- **单书增量**：`scope: "books"` 时只更新指定书籍，其余书目保持不变。
- **内置升级**：App 启动时先比较整包 `contentVersion`；当本地因删除/恢复书籍导致版本号高于 APK 内置版本时，再按 `books.<id>.bookVersion` / `contentHash` 仅升级有变化的书目，并保留本地删除状态。
- **PDF 与索引**：随书籍目录一起打包和升级；阅读时优先读取本地内容包文件，缺失时回退到 APK 内置资产。

---

## 制作内容包

内容包由工作区根目录的制卡流水线生成（`knowledge/build.py` 是唯一校验与导出闸门）。

### 制作流程

```text
教材 PDF（文字层提取或 OCR）
        │
        ▼
md/<书>.md + .index.json          # 页码 p.N 与块锚点 bNNNNN
        │  结构扫描 → 概念 / 关系 → 卡片编辑源 → 考纲范围
        ▼
knowledge/concepts/<bookId>.json
knowledge/relations/<bookId>.json
knowledge/cards/<bookId>.json
knowledge/exam_scope/<bookId>.json
        │
        ▼
python knowledge/build.py        # 校验卡片 id、页码、锚点与概念引用
        │
        ├─ assets/content/books/<bookId>/...   # 写入 App 内置内容包
        ├─ dist/content/flash-content-<版本>.zip
        └─ anki/<bookId>.tsv
```

### 关键步骤

1. **注册教材**：在 `knowledge/books.json` 中添加书目的 `bookId`、书名、Markdown 路径、页码偏移等。
2. **准备正文**：运行 `python run_pipeline.py` 完成 PDF → Markdown → 结构、概念、关系、卡片与考纲范围；也可单独修改 `knowledge/cards/<bookId>.json`。
3. **标记考试范围**：编辑 `knowledge/exam_scope/<bookId>.json`，运行 `python knowledge/mark_exam_scope.py` 将 `examScope` 写入概念；需要补充未覆盖考点时运行 `fill_missing_cards.py`。
4. **准备 PDF 定位（可选）**：将教材 PDF 放到 `资料/教材/`，运行 `python pdf_block_index.py <bookId>` 生成文段坐标索引，再把 PDF 与索引放入 `books/<bookId>/pdf/`。
5. **校验与导出**：

   ```powershell
   # 仅校验，不写文件
   python knowledge/build.py --check

   # 校验并导出完整内容包到 assets/content 与 dist/content
   python knowledge/build.py

   # 额外导出指定书的单书增量 zip
   python knowledge/build.py --book-zip sociology
   ```

6. **在 App 中加载**：重新构建 APK 使内置内容生效；也可将导出的 zip 传到手机，在「设置 → 导入内容包」中导入。

详细流水线说明见工作区根目录 `README.md`。

---

## 快速开始

### 环境

- **JDK 17+**
- **Android SDK 36**（compileSdk / targetSdk 36，minSdk 26）
- Android 设备或模拟器（Android 8.0 及以上）

### 构建与安装

```powershell
$env:JAVA_HOME = "<你的 JDK 路径>"
$env:ANDROID_HOME = "<你的 Android SDK 路径>"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

.\gradlew.bat assembleRelease --console=plain
adb install -r app\build\outputs\apk\release\flashbook-2.2.apk
```

- 默认构建包含内置内容包（`assets/content/`），产物为 `flashbook-2.2.apk`。
- **空内容包版本**：仅保留《使用说明》PDF 作为书架上的书籍，其余内容通过导入内容包获得。构建前把 `assets/content/` 与 `assets/shelf.json` 替换为只含 `guide` 书目的最小内容包，然后执行 `.\gradlew.bat assembleRelease -PemptyContent=true`，产物为 `flashbook-2.2-empty.apk`；构建后恢复原内容包。
- Release 包当前使用 debug 签名，便于本地安装测试；正式分发前请替换为自己的签名配置。

### 发布与更新日志

应用内「关于 → 更新记录」优先请求 GitHub Releases API（配置在 `app/src/main/java/com/flashcard/app/ui/GitHubReleases.kt`）：

- Release tag 建议使用 `vX.Y` 形式；
- 正文使用 Markdown 标题（`## 分类`）与列表（`- 条目`）；
- 无网络或暂无 Release 时回退到内置 `AppChangelog`（当前包含 2.2 更新日志）。

---

## 项目结构

```text
flashcard-android/
├─ app/
│  ├─ build.gradle.kts                # 版本 2.2 / versionCode 15
│  └─ src/main/
│     ├─ assets/
│     │  ├─ content/                  # schema 3 内容包（manifest + books/<bookId>）
│     │  └─ shelf.json                # 书架排序偏好
│     ├─ java/com/flashcard/app/
│     │  ├─ MainActivity.kt
│     │  ├─ core/
│     │  │  ├─ AppKernel.kt            # 数据库、内容、同步与复习入口
│     │  │  ├─ annotate/               # 笔迹与文本标注存储/编解码
│     │  │  ├─ content/                # 内容包导入、校验、版本合并
│     │  │  ├─ db/                     # SQLite 建表与 DAO
│     │  │  ├─ fsrs/                   # FSRS-6 算法
│     │  │  ├─ review/                 # 调度、队列规划与复习仓库
│     │  │  └─ sync/                   # 局域网 / OneDrive 同步
│     │  ├─ model/                     # 书籍、卡片、概念、习题、客观题等模型
│     │  └─ ui/                        # Compose 页面与组件
│     │     ├─ PdfReader.kt            # PDF 渲染、定位、缩放与平移
│     │     ├─ ExerciseScreen.kt       # 习题页与考试范围筛选
│     │     ├─ ExamDocsScreen.kt       # 考试相关文档
│     │     ├─ TextAnnotationUi.kt     # 文本标记
│     │     ├─ AnnotationInk.kt        # 笔迹墨迹层
│     │     ├─ CardSkin.kt             # 卡片皮肤
│     │     └─ Changelog.kt            # 内置更新日志
│     └─ res/                          # 图标、启动图标、字体子集与多语言资源
└─ docs/screenshots/                   # README 展示截图与项目图标
```

---

## 工作原理

- **内容加载**：`ContentStore.ensureSeeded()` 启动时从 APK 资产灌入内容包，并按全包/单书版本与摘要做升级；`CardsRepository` 从 SQLite 读取卡片，`BooksRepository` / `KnowledgeRepository` / `ExerciseRepository` 从本地内容目录读取正文与索引。
- **PDF 定位**：`pdf/<bookId>_index.json` 将块锚点映射到 PDF 页与归一化矩形；`PdfReader` 用 `PdfRenderer` 渲染页面，在命中锚点时高亮闪烁，并以 1x–4x 缩放矩阵同步变换页面与高亮框。
- **复习调度**：`ReviewRepository` 从 SQLite 读取状态，经队列规划器生成今日队列，评分时由 `ReviewScheduler` + `FsrsEngine` 计算下次到期时间。
- **阅读分页**：`ReaderScreen` 在后台用 `TextMeasurer` 将 Markdown 块切分为页面，记录锚点与进度。
- **知识网络与考试**：`concepts.json` 与 `relations.json` 定义概念及关系；卡片按 `conceptIds` 关联概念，其 `examScope` 驱动卡片页与课后题页的「考」筛选。
- **标注与同步**：`AnnotationStore` 保存笔迹与文本标记；`SyncEngine` 生成设备快照，`SyncMerge` 按 ID + 更新时间合并，局域网通过 NSD/UDP 发现与双向配对码连接。

---

## 数据与隐私

- 复习记录、阅读进度、收藏、回收站、考试安排、笔迹与文本标记保存在本机 SQLite、SharedPreferences 与 `app_meta` 中。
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

日常改动建议在真机或模拟器上验证：

1. 书架页书籍长按删除/取消与三页小组件；
2. 卡片页翻面、评分、轮转动画、笔模式与文本标记；
3. 社会学卡片页与课后题页的「考」筛选；
4. 教材 / PDF 模式切换、文段跳转高亮与双指缩放；
5. 局域网同步日志与关于页更新记录。

---

## 已知限制

- 目前仅提供 Android 客户端，没有桌面版或 iOS 版。
- 笔模式仅面向大屏平板启用，手机端只读显示同步笔迹。
- 局域网同步依赖同一可互通网络；校园网客户端隔离、部分公共 Wi-Fi 下无法发现对端。
- 应用内置教材、PDF 与卡片内容仅用于学习研究，文字与图片版权归原出版方所有。
- Release 包目前使用 debug 签名，不适合直接用于正式分发。
- 隶书字形子集仅包含“收藏”等少量装饰文字，不适用于其他文本。
- 仓库暂未附带 `LICENSE` 文件，开源协议尚未确定。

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
| [Jetpack Ink](https://developer.android.com/jetpack/androidx/releases/ink) | 笔迹绘制与存储 | Apache-2.0 |
| [IconPark](https://github.com/bytedance/IconPark) | 界面图标 | Apache-2.0 |
| FSRS-6 | 间隔重复调度算法实现 | 算法公开，具体许可待确认 |
| 隶书字形子集 | 界面“收藏”装饰文字 | 待确认 |

---

<p align="center">
  <sub>纸牌书 · FlashBook — 把教材读成自己的知识卡片。</sub>
</p>
