<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_lingtie_standard.png" width="108" alt="LingTie" />

# 灵贴 · LingTie

**简洁、无广告、高度可自定义的非官方第三方百度贴吧客户端**

[![Build](https://github.com/jin66god/TiebaLite/actions/workflows/build.yml/badge.svg?branch=4.0-dev)](https://github.com/jin66god/TiebaLite/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/jin66god/TiebaLite?display_name=tag&sort=semver&color=2ea043)](https://github.com/jin66god/TiebaLite/releases)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Android-6.0%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7f52ff?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285f4?logo=jetpackcompose&logoColor=white)

</div>

---

## 📌 简介

**灵贴（LingTie）** 是一款**非官方**的百度贴吧 Android 客户端，主打清爽、无广告、可自定义的浏览与发帖体验。支持 Android 6.0 及以上系统，界面基于 Jetpack Compose 构建。

> ⚠️ **免责声明**：本软件及源码仅供学习交流使用，**严禁用于商业用途**。本客户端与百度官方无关；使用本客户端可能违反百度贴吧服务条款，请自行承担相关风险。

---

## ✨ 功能特性

### 🧊 悬浮液态玻璃底栏
- 毛玻璃胶囊 Dock：边缘折射、按压缩放与高光、按住拖拽切换、滚动时自动隐藏
- 跟随主题与深浅色模式，Android 13 以下自动降级为简洁样式
- 可在「设置 → 个性化 → 自定义设置」开关悬浮底栏，在「设置 → 浏览习惯」开关滚动自动隐藏

### 🔔 消息中心
- 三栏消息：**回复我的 / 提到我的 / 赞我的**
- 各分栏独立红点 + 底栏「消息」总未读角标（超过 99 显示 `99+`）
- 双击底栏「消息」一键已读；双击顶部分栏标签快速定位未读
- 点击回复通知可直接定位到目标楼层并高亮提示
- 新回复提醒：通知权限按需开启，不强制弹窗

### 📖 浏览与阅读
- **纯净无广告**：无内置广告位
- **楼中楼图片**：支持显示子楼回复中的图片
- **内容过滤**：动态 / 热榜自动过滤直播贴
- **贴内功能**：只看楼主、倒序浏览、收藏楼层、小尾巴、屏蔽设置
- **内置浏览器**：自动识别贴吧链接，可自定义打开方式
- **沉浸阅读**：纯文本阅读模式

### 🎨 外观与自定义
- **5 套内置图标**：标准（默认）/ 浅色模式 / 深色模式 / 极简单色 / Material You，可在「设置 → 个性化 → 自定义设置 → 应用图标」中随时切换
- 主题色、夜间模式、跟随系统、透明主题（实验性）、字体大小
- 液态玻璃底栏与滚动自动隐藏可自由开关

### 👤 账号与签到
- 多账号管理
- **一键签到**：支持定时自动签到（需开启自启动并忽略电池优化）；单个吧签到失败默认跳过，不中断整轮签到

### 🛠️ 近期修复
- 适配新版发帖接口，发帖 / 回帖 / 楼中楼恢复正常
- 拉黑 / 解除黑名单改用官方 protobuf 接口，并保留旧接口兜底
- 修复首页双列 / 多列下吧名被分词截断的问题
- 选图前自动申请存储权限，修复 Android 9 及以下选图崩溃
- 修复楼中楼图片显示、签到失败中断等问题

---

## 📥 下载安装

前往 [**Releases**](https://github.com/jin66god/TiebaLite/releases) 页面下载最新版本 APK：

| 项目 | 说明 |
| --- | --- |
| 应用名称 | 灵贴（LingTie） |
| 安装包命名 | `release-<版本号>.<versionCode>.apk`（如 `release-4.0.2.390103.apk`） |
| 版本与标签 | Release 名称 `4.0.2`，对应 tag `v4.0.2` |
| 混淆映射 | 不随 Release 发布；由 Actions Artifacts 提供 `mapping-<版本号>`（保留 30 天） |
| 系统要求 | Android 6.0（API 23）及以上 |
| 包名 | `com.huanchengfly.tieba.post`，可与官方贴吧客户端共存 |

> 安装前请确认来源可信，并在系统设置中允许安装未知来源应用。

---

## 🛠️ 从源码构建

**环境要求**：JDK 17 · Android SDK（`compileSdk 36` / `buildToolsVersion 36.0.0`）

```bash
# 克隆仓库
git clone https://github.com/jin66god/TiebaLite.git
cd TiebaLite

# 构建 Release APK 与混淆映射
./gradlew assembleRelease
# 产物位于 app/build/outputs/apk/release/
```

如需本地使用自定义签名，在仓库根目录创建 `keystore.properties`（已被 `.gitignore` 忽略）：

```properties
keystore.file=your-release.jks
keystore.password=your_store_password
keystore.key.alias=your_key_alias
keystore.key.password=your_key_password
```

---

## 🔄 CI 与发布流程

推送 `4.0-dev` 分支或 `v*` tag 时，GitHub Actions 自动执行：

1. 使用 JDK 17 编译 `assembleRelease`
2. 读取 `output-metadata.json` 中的 `versionName` / `versionCode`
3. 将 APK 发布到 **Releases**：Release 名称 = `versionName`，tag = `v<versionName>`
4. 将混淆映射 `mapping.txt` 上传为 Actions Artifacts（`mapping-<versionName>`，保留 30 天）

需要在仓库的 Secrets / Variables 中配置签名信息：

| 类型 | 名称 | 说明 |
| --- | --- | --- |
| Secret | `KEYSTORE` | 签名文件 base64 |
| Secret | `RELEASESTOREPASSWORD` | keystore 密码 |
| Secret | `RELEASEKEYPASSWORD` | key 密码 |
| Variable | `RELEASE_KEYSTORE` | 签名文件名 |
| Variable | `RELEASE_KEY_ALIAS` | key 别名 |

**版本号规则**：`application.properties` 中维护正式版本号，如 `versionName=4.0.2`、`isPreRelease=false`、`versionCode` 同步递增。每发一版递增末位（`4.0.3`、`4.0.4`…），Release 名称与 tag 自动对应，不附加提交哈希。

---

## 📝 更新日志

### 4.0.2 · 2026-12

- 应用更名为「灵贴（LingTie）」，桌面显示名称改为 `LingTie`
- 全新 5 套内置图标，默认使用「标准（primary）」图标：
  - 标准（默认）/ 浅色模式 / 深色模式 / 极简单色 / Material You
  - 安装后可在「设置 → 个性化 → 自定义设置 → 应用图标」中随时切换
- 关于页图标与「开源代码」链接更新为本仓库
- 其余细节优化

### 4.0.1 · 2026-12

- 新增悬浮液态玻璃底栏：毛玻璃胶囊 Dock、边缘折射、按压缩放与高光、按住拖拽切换、滚动自动隐藏，Android 13 以下自动降级
- 新增「赞我的」消息分栏，各分栏独立红点与底栏总未读角标
- 双击底栏「消息」一键已读；双击顶部分栏标签定位未读
- 点击回复通知可定位并高亮目标楼层
- 支持楼中楼图片显示
- 过滤动态 / 热榜直播贴
- 一键签到默认跳过失败贴吧
- 修复：适配新版发帖接口、选图前申请存储权限、首页吧名分词截断、拉黑改用官方 protobuf 接口（旧接口兜底）
- 版本号改用 `4.0.1` 正式版本格式，Release 名称与 tag 不再带提交哈希

### 4.0.0-beta.2 · 2026-08

- 移除启动时的通知权限请求横幅，通知权限改为按需授权

---

## 🐛 问题反馈

- 通过仓库的 **Issues** 反馈，请使用「Bug 反馈 / 功能建议」模板
- 提交 Bug 时请附上：机型与系统版本、应用版本号、复现步骤（如有截图或日志更好）

---

## ⚖️ 许可与声明

- 本项目以 [GNU General Public License v3.0](LICENSE) 开源
- 本软件为第三方非官方客户端，与百度公司及百度贴吧官方无任何关联
- 贴吧相关 API 与内容版权归百度及原内容创作者所有
- 请在遵守当地法律法规及社区规范的前提下使用本项目，因使用本软件产生的一切后果由使用者自行承担

<div align="center">

**如果觉得好用，欢迎点一个 ⭐ Star 支持持续更新**

</div>
