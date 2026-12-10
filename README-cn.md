# SmartExchange

[English](README.md) | [中文](README-cn.md)

SmartExchange是一款追踪货币汇率、黄金和比特币行情的Android软件。

## 特点

- 可个性化定制的货币汇率、24K纯金和比特币价格对比界面；
- 多种阿根廷货币汇率参考，包括官方汇率、Dollar Blue、MEP、CCL等；
- 快速筛选需要的汇率；
- 货币汇率换算、24小时价值变化和历史价值对比（软件支持时）；
- Android小插件；
- 支持中文、英文和西班牙文。

数据来源于公开数据库如Frankfurter、DolarAPI、XAUS和Kraken。价值仅作为参考且根据不同来源的更新时间会主线价值浮动。

## 下载
### 仓库
点击[GitHub Releases](https://github.com/Ts-Gao/SmartExchange/releases)下载安装包

### 编译
1. Install Android Studio with Android SDK 37 and JDK 11 or newer.
2. Open this project in Android Studio and allow Gradle sync to complete.
3. Build the debug app with:

   ```sh
   ./gradlew :app:assembleDebug
   ```

The app requires Android 12 (API 31) or newer.
