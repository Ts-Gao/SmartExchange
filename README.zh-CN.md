# SmartExchange

[English](README.md) · [下载最新版 Android 安装包](https://github.com/Ts-Gao/SmartExchange/releases/latest)

查看[版本更新说明](CHANGELOG.md)。

SmartExchange 是一款 Android 汇率与资产价格应用，可查看货币、24K 黄金克价和比特币价格，并在支持的资产之间换算。

## 功能

- 自定义主页对比项，查看法币、每克 24K 黄金和比特币价格。
- 查看阿根廷比索汇率口径，包括 Dollar Blue、官方、MEP 和 CCL。
- 使用货币及资产筛选、重复对比项管理和置顶功能。
- 点击对比卡片即可通过放大过渡进入详情，查看清晰的价格/时间刻度、最高/最低价、触摸读数，以及 24 小时、7 天或数据源支持的全部历史。
- 主页和详情提供四种外观与三种曲线背景：主题渐变、简洁网格和深色面板。
- 使用换算器，查看 24 小时涨跌、报价来源和更新时间。
- Android 桌面小组件提供 2×1、3×2 和 4×2 尺寸，可按空间显示完整价格、24 小时涨跌和迷你曲线。
- 刷新与重启后保留本地偏好设置及上次成功报价。
- 支持简体中文、英语和西班牙语。

报价来自 Frankfurter、DolarAPI、XAUS、Kraken 等公开数据源。价格仅供参考，不同数据源的更新频率可能不同。

## 下载

前往 [GitHub Releases 最新版本页面](https://github.com/Ts-Gao/SmartExchange/releases/latest)，下载 APK 并在 Android 设备上安装。应用要求 Android 12（API 31）或更高版本。

## 构建

1. 安装 Android Studio、Android SDK 37 和 JDK 11 或更高版本。
2. 在 Android Studio 中打开本项目并完成 Gradle 同步。
3. 运行以下命令构建调试版：

   ```sh
   ./gradlew :app:assembleDebug
   ```
