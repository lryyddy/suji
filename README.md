# 素记 (SuJi)

一款纯离线、极简、零权限的 Android 手动记账应用，遵循 Google Material 3（Material You）设计规范，面向 Android 12+ (`arm64-v8a`) 设备打造。

## 核心特性

- **绝对离线与隐私安全**
  - 不声明 `INTERNET` 及任何存储读写权限，关闭系统自动云备份（`allowBackup="false"`），数据 100% 存储在本地。
  - 无后台常驻进程、无定时轮询，平时零额外耗电。
- **桌面快捷控件 + 半屏悬浮速记**
  - 提供 **1×1 透明悬浮玉璧微件** 与 **2×2 素雅月度方卡** 两个独立规格小组件，适配主流国产桌面与原生桌面，随壁纸自动动态取色。
  - 点击桌面小组件直接弹出透明背景半屏记账面板，支持分类动态提示语、历史高频明细快捷联想胶囊与内置 `+`/`-` 计算器键盘，保存后自动退回桌面。
  - 支持「再记」连续录入与历史账单「再记同款」。
- **明细与统计**
  - 按月浏览收支汇总与按天分组流水，支持隐藏金额隐私开关（首页、统计、备份预览与 2×2 桌面卡片同步遮挡）。
  - 支持按关键词、分类及精确金额搜索历史账单，删除账单支持撤销。
  - 提供按月 / 按年、支出 / 收入多维度环形占比图、分类排行下钻明细与趋势柱状图。
- **本地备份与换机迁移**
  - 基于 Android 原生系统文件选择器（SAF）实现零权限导出 / 导入。
  - 支持 `.json` 全量备份与恢复（导入前严格校验并展示账单摘要预览，支持按 UUID 合并去重或覆盖恢复，覆盖前自动原子保存本地恢复点）。
  - 支持导出带 UTF-8 BOM 与防公式注入处理的 `.csv` 表格，可直接用 Excel 打开。

## 环境与构建

- **最低系统要求**：Android 12（API 31）及以上
- **指令集**：`arm64-v8a`
- **技术栈**：Kotlin · Jetpack Compose · Material 3 · Room · DataStore Preferences · Kotlinx Serialization

### 正式版签名构建

在项目根目录或上一级目录创建 `keystore.properties`（已被 `.gitignore` 忽略）：

```properties
storeFile=path/to/release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

执行构建：

```bash
gradle :app:assembleRelease
```

## 下载安装

请前往本仓库的 [Releases](https://github.com/lryyddy/suji/releases) 页面下载最新正式签名版 APK 安装使用。
