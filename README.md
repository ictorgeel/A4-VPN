# A4 Android VPN

A native Kotlin + Jetpack Compose Android VPN client with Burmese UI. It targets Android 7.0 (API 24) through Android 15 (API 35), creates a real Android `VpnService` TUN, excludes its own package to prevent routing loops, and starts sing-box through the official `CommandServer`/`PlatformInterface` API.

## libbox.aar

The checked-in `app/libs/libbox.aar` is the official singbox-android/libbox 1.14.7 release artifact. If replacing it, keep the package/API compatible with the current `SingBoxManager.kt`. The upstream library is GPL-3.0; review licensing before distribution.

## Remote server JSON

Set `Constants.SERVER_JSON_URL` to your GitHub raw JSON endpoint. Each item must contain `id`, `name`, `category`, `plan`, `protocol`, and a sing-box `outbound` object. The app caches the last successful response in SharedPreferences and has two fallback entries for first launch.

## Build

```bash
./gradlew assembleDebug
```

The first connection requires Android's system VPN consent dialog. A working server credential must replace the two intentionally non-routable demo placeholders.
