package com.huanchengfly.tieba.post.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.huanchengfly.tieba.post.App
import kotlinx.collections.immutable.persistentListOf

object LauncherIcons {
    /** 01_standard_primary：默认图标（MainActivityV2 本体） */
    const val ICON_STANDARD_PRIMARY = "com.huanchengfly.tieba.post.MainActivityV2"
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
}

object AppIconUtil {
    const val PREF_KEY_APP_ICON = "app_icon"

    private val context: Context
        get() = App.INSTANCE

    private val appPreferences: AppPreferencesUtils
        get() = context.appPreferences

    fun setIcon(icon: String = appPreferences.appIcon ?: LauncherIcons.DEFAULT_ICON) {
        val newIcon = if (LauncherIcons.ICONS.contains(icon)) {
            icon
        } else LauncherIcons.DEFAULT_ICON
        LauncherIcons.ICONS.forEach {
            if (it == newIcon) {
                context.packageManager.enableComponent(ComponentName(context, it))
            } else {
                context.packageManager.disableComponent(ComponentName(context, it))
            }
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
