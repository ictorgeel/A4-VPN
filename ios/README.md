# A4 VPN for iOS (early implementation)

This branch adds a native SwiftUI A4 VPN shell, grouped Free/VIP catalog view, country-code/flag handling, App Group cache, cached-first VIP state, device heartbeat compatible with `/api/v1/device/status`, and Network Extension/Xcode project configuration. The only existing-app change is a minimal A4 Admin Users-row version label adjustment: it recognizes the `Apple` brand and labels the existing OS-version field as iOS. The backend currently calls that field `androidVersion`, so iOS sends its release value there for compatibility without a database migration; Android VPN/service code and unrelated files remain unchanged.

## Critical status

The Packet Tunnel extension entry point is present but fails closed by design. The actual Libbox `CommandServer`/`PlatformInterface` bridge is not yet implemented. Therefore this is **not yet a usable VPN app or installable IPA**, and no claim is made that tunnel traffic works. The build workflow builds official sing-box v1.14.7's iOS XCFramework from GPLv3 source, but successful Xcode compilation and a real iPhone tunnel test are still required after completing that bridge.

## Local Mac setup

Requirements: macOS with Xcode 16+, Go matching the pinned sing-box builder requirements (the CI currently uses Go 1.26.11), XcodeGen, and an Apple Developer team with the Network Extension capability. From repository root: `./ios/scripts/build-libbox.sh`; then `cd ios && xcodegen generate`; open `A4VPN.xcodeproj`; set the same Team and a unique bundle ID for the app and extension; register App Group `group.com.a4vpn.ios`; enable Network Extensions / Packet Tunnel for both identifiers; allow Xcode to provision both targets; choose a connected iPhone and Build/Run. Apple Developer signing is mandatory for physical installation. The current provider intentionally fails until the Libbox bridge is completed.

## GPLv3

The sing-box core is built from the pinned upstream `SagerNet/sing-box` tag `v1.14.7`. Its GPLv3 license and notices are retained in the generated framework build output; review `ios/Resources-SINGBOX-LICENSE.txt` after running the build script and include the corresponding source offer/source materials when distributing the app. The sing-box project additionally restricts use of its name/association; A4 VPN does not claim to be an official SagerNet product.
