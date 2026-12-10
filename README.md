# SmartExchange

[简体中文](README.zh-CN.md) · [Download latest Android release](https://github.com/Ts-Gao/SmartExchange/releases/latest)

See [release notes](CHANGELOG.md) for the latest changes.

SmartExchange is an Android app for checking currency, gold, and Bitcoin prices, comparing market rates, and converting between supported assets.

## Features

- Custom home comparisons for currencies, 24K gold per gram, and Bitcoin.
- Argentine peso rate types, including Dollar Blue, Official, MEP, and CCL.
- Currency and asset filters, duplicate comparison handling, and pinning.
- Tap a comparison card to open an animated detail view with readable price/time axes, high/low values, touch-to-inspect points, and 24-hour, 7-day, or available full history.
- Choose four home/detail appearances and three chart backgrounds: theme gradient, clean grid, or dark panel.
- Converter, 24-hour price changes, and source/update details.
- Configurable Android home-screen widgets in 2×1, 3×2, and 4×2 sizes, with room for full prices, 24-hour changes, and a mini chart.
- The full displayed quote and local comparison/widget preferences are retained across refreshes and restarts.
- Chinese, English, and Spanish interface.

Quotes use public sources such as Frankfurter, DolarAPI, XAUS, and Kraken. Prices are references and may update at different intervals depending on the source.

## Build

1. Install Android Studio with Android SDK 37 and JDK 11 or newer.
2. Open this project in Android Studio and allow Gradle sync to complete.
3. Build the debug app with:

   ```sh
   ./gradlew :app:assembleDebug
   ```

The app requires Android 12 (API 31) or newer.

## Download

Download the latest APK from the [GitHub Releases page](https://github.com/Ts-Gao/SmartExchange/releases/latest).
