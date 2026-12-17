import Foundation

enum SharedStore {
    static let group = "group.com.a4vpn.ios"
    static var defaults: UserDefaults { UserDefaults(suiteName: group) ?? .standard }
    static let serverURL = URL(string: "https://raw.githubusercontent.com/ictorgeel/A4-VPN/main/a4_config.json")!
    static let apiBase = URL(string: "https://a4vipapi-377pa6j6.manus.space")!
    static let selectedIDKey = "selectedServerID"
    static let configKey = "activeTunnelConfig"
    static let cacheKey = "serverCatalog"
    static let vipKey = "vipVerifiedActive"
    static let expiryKey = "vipExpiry"
    static func container() -> URL? { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group) }
}
