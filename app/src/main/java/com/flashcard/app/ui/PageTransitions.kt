package com.flashcard.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

/** 全局统一子页进入动画：右侧滑入 + 淡入 */
fun pageEnterFromRight(): EnterTransition =
    slideInHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing)) { it } +
        fadeIn(tween(180))

/** 全局统一子页返回动画：向右滑出 + 淡出 */
fun pageExitToRight(): ExitTransition =
    slideOutHorizontally(animationSpec = tween(240, easing = FastOutSlowInEasing)) { it } +
        fadeOut(tween(160))

/** 左侧抽屉进入动画 */
fun pageEnterFromLeft(): EnterTransition =
    slideInHorizontally(animationSpec = tween(280, easing = FastOutSlowInEasing)) { -it } +
        fadeIn(tween(180))

/** 左侧抽屉返回动画：向左滑出 + 淡出 */
fun pageExitToLeft(): ExitTransition =
    slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it } +
        fadeOut(tween(160))
