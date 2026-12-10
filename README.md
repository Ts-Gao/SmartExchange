# SmartExchange

[English](README.md) | [中文](README-cn.md)

SmartExchange is an Android app for checking currency, gold, and Bitcoin prices, comparing market rates, and converting between supported assets.

## Features

- Custom home comparisons for currencies, 24K gold per gram, and Bitcoin.
- Argentine peso rate types, including Dollar Blue, Official, MEP, and CCL.
- Currency and asset filters, duplicate comparison handling, and pinning.
- Converter, 24-hour price changes, and price history where available.
- Configurable Android home-screen widgets with periodic best-effort refresh.
- Chinese, English, and Spanish interface.

Quotes use public sources such as Frankfurter, DolarAPI, XAUS, and Kraken. Prices are references and may update at different intervals depending on the source.

## Download

### Release

Click [GitHub Releases](https://github.com/Ts-Gao/SmartExchange/releases) in order to download.

### Build

1. Install Android Studio with Android SDK 37 and JDK 11 or newer.
2. Open this project in Android Studio and allow Gradle sync to complete.
3. Build the debug app with:

   ```sh
   ./gradlew :app:assembleDebug
   ```

The app requires Android 12 (API 31) or newer.
