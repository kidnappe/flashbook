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
