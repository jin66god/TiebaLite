package com.huanchengfly.tieba.post.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.huanchengfly.tieba.post.App
import kotlinx.collections.immutable.persistentListOf

/**
 * 桌面图标（5 套内置）：
 * - [HOST]（MainActivityV2）是纯宿主：不挂 LAUNCHER/图标、永远 enabled，
 *   负责全部 VIEW 深链（tblite / unidispatch / http(s) tieba.baidu.com）；
 * - 每个可选图标（含默认）都是一个 activity-alias，只负责桌面入口；
 *   切换图标只切换 alias 的启用状态，永远不会禁用宿主。
 */
object LauncherIcons {
    const val HOST = "com.huanchengfly.tieba.post.MainActivityV2"

    /** 01_standard_primary（默认） */
    const val ICON_STANDARD_PRIMARY = "com.huanchengfly.tieba.post.MainActivityIconDefault"

    /** 02_light_mode */
    const val ICON_LIGHT_MODE = "com.huanchengfly.tieba.post.MainActivityIconLight"

    /** 03_dark_mode */
    const val ICON_DARK_MODE = "com.huanchengfly.tieba.post.MainActivityIconDark"

    /** 04_minimalist_mono */
    const val ICON_MINIMALIST_MONO = "com.huanchengfly.tieba.post.MainActivityIconMono"

    /** 05_adaptive_material_you */
    const val ICON_MATERIAL_YOU = "com.huanchengfly.tieba.post.MainActivityIconMaterialYou"

    const val DEFAULT_ICON = ICON_STANDARD_PRIMARY

    val ICONS = persistentListOf(
        ICON_STANDARD_PRIMARY,
        ICON_LIGHT_MODE,
        ICON_DARK_MODE,
        ICON_MINIMALIST_MONO,
        ICON_MATERIAL_YOU,
    )

    /**
     * 旧版本存过的值（宿主 `...MainActivityV2` 作默认图标、以及历史图标别名）
     * 统一归一化到当前 5 套内置图标；未知值回退默认。
     */
    fun normalize(icon: String?): String =
        if (icon != null && ICONS.contains(icon)) icon else DEFAULT_ICON
}

object AppIconUtil {
    const val PREF_KEY_APP_ICON = "app_icon"

    private val context: Context
        get() = App.INSTANCE

    private val appPreferences: AppPreferencesUtils
        get() = context.appPreferences

    fun setIcon(icon: String = appPreferences.appIcon ?: LauncherIcons.DEFAULT_ICON) {
        val newIcon = LauncherIcons.normalize(icon)
        LauncherIcons.ICONS.forEach {
            if (it == newIcon) {
                context.packageManager.enableComponent(ComponentName(context, it))
            } else {
                context.packageManager.disableComponent(ComponentName(context, it))
            }
        }
        // 宿主永远保持启用，保证通知 / 深链 / 显式 Intent 不受图标切换影响
        val host = ComponentName(context, LauncherIcons.HOST)
        if (context.packageManager.getComponentEnabledSetting(host)
            != PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        ) {
            context.packageManager.enableComponent(host)
        }
    }

    /**
     * 启动时一次性迁移：
     * - 旧版 4.0.2 及之前把默认图标绑在宿主 MainActivityV2 上，选其它图标会禁用宿主；
     * - 迁移时重新启用宿主、按已选图标重置 5 个别名的启停状态，并把旧偏好值归一化写回。
     * 状态一致时为 no-op。
     */
    fun migrateIconComponents() {
        val pm = context.packageManager
        fun state(icon: String) = pm.getComponentEnabledSetting(ComponentName(context, icon))

        if (state(LauncherIcons.HOST) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
            pm.enableComponent(ComponentName(context, LauncherIcons.HOST))
        }

        val chosen = LauncherIcons.ICONS.firstOrNull {
            it != LauncherIcons.DEFAULT_ICON &&
                state(it) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: LauncherIcons.DEFAULT_ICON

        LauncherIcons.ICONS.forEach { icon ->
            val component = ComponentName(context, icon)
            if (icon == chosen) {
                if (state(icon) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                    pm.enableComponent(component)
                }
            } else if (state(icon) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                pm.disableComponent(component)
            }
        }

        val stored = appPreferences.appIcon
        val normalized = LauncherIcons.normalize(stored)
        if (stored != normalized) {
            appPreferences.appIcon = normalized
        }
    }

    /**
     * 启用组件
     *
     * @param componentName 组件名
     */
    fun PackageManager.enableComponent(componentName: ComponentName) {
        setComponentEnabledSetting(
            componentName,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
    }

    /**
     * 禁用组件
     *
     * @param componentName 组件名
     */
    fun PackageManager.disableComponent(componentName: ComponentName) {
        setComponentEnabledSetting(
            componentName,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}
