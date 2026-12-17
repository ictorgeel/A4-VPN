import Foundation
import NetworkExtension
import SwiftUI

@MainActor final class VPNViewModel: ObservableObject {
    @Published var servers: [A4Server] = BackendClient.shared.cachedCatalog()
    @Published var selectedID = SharedStore.defaults.string(forKey: SharedStore.selectedIDKey) ?? ""
    @Published var connected = false
    @Published var connecting = false
    @Published var vipActive = SharedStore.defaults.bool(forKey: SharedStore.vipKey) && ((SharedStore.defaults.object(forKey: SharedStore.expiryKey) as? Date ?? .distantPast) > Date())
    @Published var dark = SharedStore.defaults.bool(forKey: "darkTheme")
    @Published var message = ""
    @Published var language = SharedStore.defaults.string(forKey: "language") ?? "my"
    private var manager: NETunnelProviderManager?
    var selected: A4Server? { servers.first { $0.id == selectedID } }
    init() {
        Task { await refreshCatalog(); await refreshVIP() }
        NETunnelProviderManager.loadAllFromPreferences { [weak self] managers, _ in
            guard let self else { return }; self.manager = managers?.first
            self.connected = self.manager?.connection.status == .connected
            NotificationCenter.default.addObserver(forName: .NEVPNStatusDidChange, object: nil, queue: .main) { [weak self] _ in
                guard let self else { return }; Task { @MainActor in self.connected = self.manager?.connection.status == .connected; self.connecting = self.manager?.connection.status == .connecting }
            }
        }
    }
    func refreshCatalog() async { do { servers = try await BackendClient.shared.catalog(); if !servers.contains(where: {$0.id == selectedID}) { selectedID = servers.first(where: {!$0.isVIP})?.id ?? "" }; saveSelection() } catch { if servers.isEmpty { message = "Server list unavailable" } } }
    func refreshVIP() async {
        do { let value = try await BackendClient.shared.checkVIP(selected: selected, connected: connected); vipActive = value.active; SharedStore.defaults.set(value.active, forKey: SharedStore.vipKey); if let expiry = value.expiresAt, let date = ISO8601DateFormatter().date(from: expiry) { SharedStore.defaults.set(date, forKey: SharedStore.expiryKey) } }
        catch { vipActive = SharedStore.defaults.bool(forKey: SharedStore.vipKey) && ((SharedStore.defaults.object(forKey: SharedStore.expiryKey) as? Date ?? .distantPast) > Date()) }
    }
    func select(_ server: A4Server) { guard !connected && !connecting else { message = "Disconnect before changing servers"; return }; guard server.enabled else { return }; guard !server.isVIP || vipActive else { message = "VIP access is required"; return }; selectedID = server.id; saveSelection() }
    private func saveSelection() { SharedStore.defaults.set(selectedID, forKey: SharedStore.selectedIDKey); guard let server = selected else { return }; let proxy = server.coreOutbound.mapValues(\.foundationValue); let config: [String: Any] = ["log": ["level":"warn"], "inbounds": [["type":"tun", "tag":"a4-tun", "address":["172.19.0.1/30", "fdfe:dcba:9876::1/126"], "auto_route":true, "strict_route":true]], "outbounds": [proxy, ["type":"direct", "tag":"direct"]], "route": ["final":"proxy"]]; if let data = try? JSONSerialization.data(withJSONObject: config), let text = String(data: data, encoding: .utf8) { SharedStore.defaults.set(text, forKey: SharedStore.configKey) } }
    func toggleVPN() { if connected { manager?.connection.stopVPNTunnel(); return }; guard let server = selected else { message = "Select a server first"; return }; guard server.enabled, !server.isVIP || vipActive else { message = "VIP access is required"; return }; connect(server) }
    private func connect(_ server: A4Server) {
        connecting = true
        NETunnelProviderManager.loadAllFromPreferences { [weak self] managers, error in
            guard let self else { return }
            let manager = managers?.first ?? NETunnelProviderManager(); let proto = NETunnelProviderProtocol(); proto.providerBundleIdentifier = "com.a4vpn.ios.packet-tunnel"; proto.serverAddress = server.name; proto.providerConfiguration = ["configContent": SharedStore.defaults.string(forKey: SharedStore.configKey) ?? ""]
            manager.protocolConfiguration = proto; manager.localizedDescription = "A4 VPN"; manager.isEnabled = true
            manager.saveToPreferences { saveError in
                guard saveError == nil else { Task { @MainActor in self.message = saveError!.localizedDescription; self.connecting = false }; return }
                manager.loadFromPreferences { _ in do { try manager.connection.startVPNTunnel(); Task { @MainActor in self.manager = manager } } catch { Task { @MainActor in self.message = error.localizedDescription; self.connecting = false } } }
            }
        }
    }
}
private extension JSONValue { var foundationValue: Any { switch self { case .string(let v): v; case .number(let v): v; case .bool(let v): v; case .object(let v): v.mapValues(\.foundationValue); case .array(let v): v.map(\.foundationValue); case .null: NSNull() } } }
