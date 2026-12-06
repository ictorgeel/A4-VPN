# A4 Android VPN

A native Kotlin + Jetpack Compose Android VPN client with Burmese UI. It targets Android 7.0 (API 24) through Android 15 (API 35), creates a real Android `VpnService` TUN, excludes its own package to prevent routing loops, and starts sing-box through the official `CommandServer`/`PlatformInterface` API.

## libbox.aar

CI downloads the official singbox-android/libbox 1.14.7 release artifact into `app/libs/libbox.aar` before building. If replacing it, keep the package/API compatible with the current `SingBoxManager.kt`. The upstream library is GPL-3.0; review licensing before distribution.

## Remote server JSON

Set `Constants.SERVER_JSON_URL` once to an HTTPS raw GitHub URL controlled by the app owner. After the APK is installed, update the JSON contents at that URL and tap `ဆာဗာစာရင်း အသစ်ယူရန်`; the app fetches the new list without an APK rebuild. The app validates the response, limits it to 1 MiB, caches the last successful response in SharedPreferences, and falls back to the cache or two built-in placeholders when offline.

The endpoint may return either a JSON array or an object containing a `servers` array. Each item must contain `id`, `name`, `category`, `plan`, `protocol`, and a sing-box 1.14+ `outbound` object. The outbound object is passed through the native libbox 1.14.7 config validator before connection.

## Build

```bash
./gradlew assembleDebug
```

The first connection requires Android's system VPN consent dialog. A working server credential must replace the two intentionally non-routable demo placeholders.

## A4 Admin

The separate `:admin` Android module builds the **A4 Admin** app. It manages `a4_config.json` through the GitHub Contents API without rebuilding the VPN app. The Settings screen accepts the repository owner, repository, branch, file path, and a classic or fine-grained Personal Access Token. The token is stored in Android encrypted private preferences and is never written to the JSON file.

The Admin app fetches the current file and its Git blob SHA, supports adding, editing, enabling/disabling, reordering, and deleting VLESS entries, and preserves unknown top-level and per-server JSON fields. It accepts both the modern lowercase `servers` array and the legacy uppercase `Servers` array. Save uses `PUT /repos/{owner}/{repo}/contents/{path}` with the current SHA and reports a 409 conflict instead of overwriting a newer remote edit.

Build the Admin APK with:

```bash
./gradlew :admin:assembleDebug
```

GitHub Actions publishes the resulting `admin-debug.apk` as the `a4-admin-debug-apk` artifact through `.github/workflows/build-admin-apk.yml`.
