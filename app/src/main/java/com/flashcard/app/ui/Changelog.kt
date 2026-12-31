package com.flashcard.app.ui

data class ChangelogSection(
    val title: String,
    val items: List<String>
)

data class ChangelogRelease(
    val version: String,
    val date: String,
    val title: String,
    val sections: List<ChangelogSection>
)

/** 应用更新日志，按版本倒序排列，展示在设置页“关于 → 更新日志” */
val AppChangelog: List<ChangelogRelease> = listOf(
    ChangelogRelease(
        version = "2.2",
        date = "2026-12-31",
        title = "使用说明、考试拖拽排序与批注弹窗",
        sections = listOf(
            ChangelogSection(
                "使用说明",
                listOf(
                    "设置 → 关于新增「使用说明」，内置 15 页竖屏图文教程，覆盖书架、卡片手势、教材与 PDF 阅读、收藏回廊、知识脑图、习题页、考试安排、文本批注与各功能开关",
                    "空内容包版本将《使用说明》PDF 直接放在书架上，打开即看图文教程"
                )
            ),
            ChangelogSection(
                "考试安排",
                listOf(
                    "每个条目左侧新增 ≡ 拖拽手柄，按住即震动并浮起，提示可以开始拖拽",
                    "上下拖动时条目跟手，越过相邻条目自动换位并立即保存；列表默认按考试时间由近到远排列"
                )
            ),
            ChangelogSection(
                "文本批注",
                listOf(
                    "点击有批注的文字区域或蓝点即可弹出批注卡片，其余区域照常翻面",
                    "批注查看与编辑弹窗改为统一的白色圆角卡片风格，引文块与分隔线更清晰"
                )
            ),
            ChangelogSection(
                "修复",
                listOf(
                    "修复考试安排拖拽排序不生效或排序丢失的问题",
                    "修复点击文本批注区域误触发卡片翻面的问题"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "2.1",
        date = "2026-12-31",
        title = "文本批注与体验修复",
        sections = listOf(
            ChangelogSection(
                "卡片标注",
                listOf(
                    "卡片文本标记新增「文本」批注：选中文字后填写批注，原文显示浅蓝底与右上角蓝点",
                    "点击蓝点可查看、修改或删除批注，批注纳入同步"
                )
            ),
            ChangelogSection(
                "内容导入",
                listOf(
                    "单书增量包支持只更新部分文件，无需重复携带教材 PDF"
                )
            ),
            ChangelogSection(
                "修复",
                listOf(
                    "考试安排编辑页事件按由近到远排序",
                    "修复直接进入卡片页按返回键退出应用的问题",
                    "修复导入内容包后书籍封面不显示的问题"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "2.0",
        date = "2026-12-31",
        title = "内容包、笔迹标注、习题与 PDF 阅读",
        sections = listOf(
            ChangelogSection(
                "内容与同步",
                listOf(
                    "内容包升级为 schema 3：每本书独立目录与版本校验，支持单书导入、删除和书架排序",
                    "支持按书目版本自动升级内置内容，保留本地书籍删除状态",
                    "同步新增局域网发现与双向合并，笔迹和文本标记纳入同步"
                )
            ),
            ChangelogSection(
                "卡片与学习",
                listOf(
                    "新增笔模式：支持多种笔刷、粗细颜色、橡皮擦与文本荧光/横线/圈选标记",
                    "新增课后题、客观题、学习通、计算题与考点/论述题页面",
                    "卡片页与社会学课后题页支持「考」字筛选并持久化",
                    "新增考试相关入口与多套卡片皮肤"
                )
            ),
            ChangelogSection(
                "PDF 阅读",
                listOf(
                    "社会学教材 PDF 迁入内容包，卡片与概念可跳转到对应文段并高亮闪烁",
                    "阅读模式新增 PDF 开关，支持文段定位、页码记忆与双指缩放平移"
                )
            ),
            ChangelogSection(
                "体验优化",
                listOf(
                    "修复层叠封面切换时新旧卡片层级跳变，优化卡片旋转与书架动画",
                    "收藏、考试相关小组件与目录抽屉交互优化",
                    "设置页文案精简，仅保留必要名称、当前值与选项标签"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.8",
        date = "2026-12-25",
        title = "关于页改版与 GitHub 更新日志",
        sections = listOf(
            ChangelogSection(
                "关于与更新记录",
                listOf(
                    "关于页改版：应用图标、版本信息、更新记录与版权声明分区展示",
                    "更新日志改为从 GitHub Releases 自动拉取，离线时使用内置日志兜底",
                    "刷新按钮移至右上角，去除英文名与平台标签，界面更简洁",
                    "版权与声明页新增 GitHub 仓库与问题反馈入口"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.7",
        date = "2026-12-25",
        title = "设置页整理与更新日志",
        sections = listOf(
            ChangelogSection(
                "设置与关于",
                listOf(
                    "设置页整合内容包、回收站、卡片大小、触感、同步指示器等入口",
                    "关于页新增版本信息与更新日志，支持按版本查看更新内容",
                    "应用更名为“纸牌书”，更新启动图标、英文资源与平板横竖屏适配",
                    "阅读器分页、翻页与目录体验优化"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.6",
        date = "2026-12-25",
        title = "局域网与 OneDrive 同步",
        sections = listOf(
            ChangelogSection(
                "双端同步",
                listOf(
                    "新增局域网同步：NSD + UDP 发现，支持热点与双 Wi-Fi 绑定",
                    "收藏、回收站、考试安排、已看次数纳入同步；同步日志倒序分色展示",
                    "新增 OneDrive 同步与数据同步页连接状态展示",
                    "支持同网自动同步与手动同步结果提示"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.5",
        date = "2026-12-25",
        title = "内容包导入",
        sections = listOf(
            ChangelogSection(
                "内容包",
                listOf(
                    "支持导入内容包并校验版本",
                    "设置页统一“导入内容包”入口，导入后自动刷新卡片与脑图数据"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.4",
        date = "2026-12-25",
        title = "书架小组件与考试安排",
        sections = listOf(
            ChangelogSection(
                "书架与小组件",
                listOf(
                    "书架页新增三页堆叠小组件：学习进度 / 考试时间 / 收藏入口，上下滑动切换",
                    "收藏小组件展示当前选中书籍的收藏数量、最近收藏与回廊书签轨道",
                    "新增考试时间安排与编辑，支持多场考试轮播查看",
                    "手动同步按钮支持持续旋转与状态指示器（同网失败红色 / 异网橙色，可设置显隐）"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.3",
        date = "2026-12-25",
        title = "收藏回廊与卡片手势",
        sections = listOf(
            ChangelogSection(
                "收藏回廊",
                listOf(
                    "新增收藏专属回廊：独立轮播、无评分栏，目录只展示本书收藏，大标题切换书籍",
                    "长按卡片中部下滑收藏/取消收藏，上滑销毁并支持撤回，回收站可恢复",
                    "收藏卡片带红色书签标记；收藏页采用暖玫背景、弯曲丝带与金色隶书“收藏”虚影",
                    "卡片内徽标、知识结构、概念卡等元素统一为暖色系"
                )
            ),
            ChangelogSection(
                "手势",
                listOf(
                    "左下角左抛、右下角右抛；左/右/上抛阈值统一以屏幕中线为准，下滑收藏阈值降低",
                    "手势越过阈值时触发震动反馈"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.2",
        date = "2026-12-25",
        title = "内容扩充与概念知识网络",
        sections = listOf(
            ChangelogSection(
                "知识网络与内容",
                listOf(
                    "扩充《思想政治教育方法论》卡片内容，新增《社会学概论》教材与卡片",
                    "新增多层次概念卡：母概念 → 子概念 → 孙概念逐层展开，可进入单层详情",
                    "新增知识结构卡、概念脑图与知识节点浮层，支持从卡片查看出处",
                    "新增卡片挖空、书籍/卡片/字段搜索与目录抽屉"
                )
            ),
            ChangelogSection(
                "卡片与学习",
                listOf(
                    "卡片尺寸新增小/中/大/特大四档，支持挖空默认显隐、子项/孙项默认折叠",
                    "每日新卡上限与目标保留率可在设置中调整并即时生效",
                    "新增卡片已看次数（眼睛计数）与回收站管理"
                )
            )
        )
    ),
    ChangelogRelease(
        version = "1.1",
        date = "2026-12-22",
        title = "内核与阅读器",
        sections = listOf(
            ChangelogSection(
                "基础能力",
                listOf(
                    "SQLite 存储 + FSRS-6 调度 + 队列驱动复习",
                    "本地 Markdown 阅读器：分页、仿真/覆盖/滚动翻页、字体与纸张主题、目录与搜索",
                    "3D 书架轮转、书籍网格与阅读进度记录",
                    "卡片页轮转样式、翻面与评分，支持按书隔离复习"
                )
            )
        )
    )
)
