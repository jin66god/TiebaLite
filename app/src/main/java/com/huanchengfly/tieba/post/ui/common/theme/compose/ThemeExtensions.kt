package com.huanchengfly.tieba.post.ui.common.theme.compose

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.huanchengfly.tieba.post.utils.ThemeUtil

val ExtendedColors.pullRefreshIndicator: Color
    get() = if (ThemeUtil.isTranslucentTheme(theme)) {
        windowBackground
    } else {
        indicator
    }

val ExtendedColors.loadMoreIndicator: Color
    get() = if (ThemeUtil.isTranslucentTheme(theme)) {
        windowBackground
    } else {
        indicator
    }

val ExtendedColors.threadBottomBar: Color
    get() = if (ThemeUtil.isTranslucentTheme(theme)) {
        windowBackground
    } else {
        bottomBar
    }

val ExtendedColors.menuBackground: Color
    get() = if (ThemeUtil.isTranslucentTheme(theme)) {
        windowBackground
    } else {
        card
    }

val ExtendedColors.invertChipBackground: Color
    get() = if (ThemeUtil.isNightMode(theme)) primary.copy(alpha = 0.28f) else accent

val ExtendedColors.invertChipContent: Color
    get() = if (ThemeUtil.isNightMode(theme)) primary else accent.contrastingContentColor()

/**
 * 柔和的卡片容器背景色：在浅色纯白画布上提供温和的色调层次，
 * 在夜间模式沿用卡片提亮色，在透明主题中保留毛玻璃通透感。
 */
val ExtendedColors.subtleCardSurface: Color
    get() = when {
        ThemeUtil.isTranslucentTheme(theme) -> card
        isNightMode -> card
        theme == "dynamic" -> chip
        else -> Color(0xFFF6F8FB)
    }

/**
 * 柔和的胶囊 / 搜索框 / 标签底色。
 */
val ExtendedColors.pillSurface: Color
    get() = when {
        ThemeUtil.isTranslucentTheme(theme) -> card
        isNightMode -> chip
        theme == "dynamic" -> chip
        else -> Color(0xFFF2F5F9)
    }

/**
 * 精致的 0.5dp 卡片发丝描边色，确保浅色、夜间、AMOLED 与透明主题下都有恰到好处的边界层次。
 */
val ExtendedColors.cardBorderColor: Color
    get() = when {
        ThemeUtil.isTranslucentTheme(theme) -> text.copy(alpha = 0.14f)
        isNightMode -> Color.White.copy(alpha = 0.08f)
        else -> text.copy(alpha = 0.07f)
    }

/**
 * 细腻的发丝分割线颜色。
 */
val ExtendedColors.subtleDivider: Color
    get() = when {
        ThemeUtil.isTranslucentTheme(theme) -> text.copy(alpha = 0.10f)
        isNightMode -> Color.White.copy(alpha = 0.07f)
        else -> text.copy(alpha = 0.06f)
    }

/**
 * 导航栏选中态柔和胶囊底色。
 */
val ExtendedColors.navBarIndicator: Color
    get() = accent.copy(alpha = if (isNightMode) 0.22f else 0.12f)

/**
 * 设置页 / 个人中心图标柔和圆形徽章底色。
 */
val ExtendedColors.iconBadgeBackground: Color
    get() = accent.copy(alpha = if (isNightMode) 0.16f else 0.10f)

/**
 * 已签到成功态柔和翠绿色。
 */
val ExtendedColors.signedBadgeColor: Color
    get() = if (isNightMode) Color(0xFF34D399) else Color(0xFF10B981)

/**
 * 点赞高亮珊瑚红。
 */
val ExtendedColors.likeActiveColor: Color
    get() = if (isNightMode) Color(0xFFFF6B81) else Color(0xFFEF4460)

/**
 * 根据背景色亮度自动计算高对比度前景文字/图标颜色。
 */
fun Color.contrastingContentColor(): Color =
    if (luminance() > 0.54f) Color(0xFF14181F) else Color.White
