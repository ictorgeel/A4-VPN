import Foundation
import Libbox
import NetworkExtension

final class PacketTunnelProvider: NEPacketTunnelProvider, CommandServerHandler, CommandClientHandler {
    private var commandServer: CommandServer?
    private var platform: A4LibboxPlatform?
    private var statsClient: Libbox.CommandClient?

    override func startTunnel(options: [String: NSObject]?, completionHandler: @escaping (Error?) -> Void) {
        guard let config = (protocolConfiguration as? NETunnelProviderProtocol)?.providerConfiguration?["configContent"] as? String, !config.isEmpty else {
            completionHandler(tunnelError("Missing server configuration")); return
        }
        guard let container = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: "group.com.a4vpn.ios") else {
            completionHandler(tunnelError("App Group container is unavailable")); return
        }
        do {
            let base = container.appendingPathComponent("A4VPN", isDirectory: true)
            let working = base.appendingPathComponent("Working", isDirectory: true)
            let temp = base.appendingPathComponent("Temp", isDirectory: true)
            try FileManager.default.createDirectory(at: working, withIntermediateDirectories: true)
            try FileManager.default.createDirectory(at: temp, withIntermediateDirectories: true)
            try setup(SetupOptions(basePath: base.path, workingPath: working.path, tempPath: temp.path,
                                   crashReportSource: "A4VPN.NetworkExtension", platformMetadata: "{}",
                                   commandServerListenPort: 0, commandServerSecret: "", logMaxLines: 2000,
                                   debug: false, oomKillerEnabled: true, oomKillerDisabled: false,
                                   oomMemoryLimit: 0, powerReportEnabled: false))
            let bridge = A4LibboxPlatform(self)
            let server = try newCommandServer(self, bridge)
            platform = bridge
            commandServer = server
            try server.start()
            try server.startOrReloadService(config, OverrideOptions(autoRedirect: false, includePackage: [], excludePackage: []))
            SharedStore.defaults.set(Date(), forKey: "vpnConnectedAt")
            let clientOptions = CommandClientOptions(commands: [CommandStatus], statusInterval: 1_000_000_000)
            if let stats = newCommandClient(self, clientOptions) {
                statsClient = stats
                DispatchQueue.global(qos: .utility).async { try? stats.connect() }
            }
            completionHandler(nil)
        } catch {
            commandServer?.closeService()
            commandServer?.close()
            try? statsClient?.disconnect()
            statsClient = nil
            commandServer = nil
            platform = nil
            completionHandler(error)
        }
    }

    override func stopTunnel(with reason: NEProviderStopReason, completionHandler: @escaping () -> Void) {
        SharedStore.defaults.removeObject(forKey: "vpnConnectedAt")
        SharedStore.defaults.set(false, forKey: "vpnTrafficAvailable")
        SharedStore.defaults.set(Int64(0), forKey: "vpnUplinkSpeed")
        SharedStore.defaults.set(Int64(0), forKey: "vpnDownlinkSpeed")
        SharedStore.defaults.set(Int64(0), forKey: "vpnUplinkTotal")
        SharedStore.defaults.set(Int64(0), forKey: "vpnDownlinkTotal")
        try? statsClient?.disconnect()
        statsClient = nil
        commandServer?.closeService()
        commandServer?.close()
        commandServer = nil
        platform = nil
        completionHandler()
    }

    func serviceStop() throws { try commandServer?.closeService() }
    func serviceReload() throws {
        guard let config = (protocolConfiguration as? NETunnelProviderProtocol)?.providerConfiguration?["configContent"] as? String else { throw tunnelError("Missing tunnel config") }
        try commandServer?.startOrReloadService(config, OverrideOptions(autoRedirect: false, includePackage: [], excludePackage: []))
    }
    func getSystemProxyStatus() throws -> SystemProxyStatus { SystemProxyStatus(available: false, enabled: false) }
    func setSystemProxyEnabled(_ enabled: Bool) throws {}
    func triggerNativeCrash() throws { throw tunnelError("Native crash trigger is disabled") }
    func writeDebugMessage(_ message: String) { NSLog("A4VPN Libbox: %@", message) }
    func connectSSHAgent() throws -> Int32 { throw tunnelError("SSH agent forwarding is unavailable on iOS") }

    // CommandClientHandler: only the status stream is requested; all other callbacks are no-ops.
    func connected() {}
    func disconnected(_ message: String) {}
    func setDefaultLogLevel(_ level: Int32) {}
    func clearLogs() {}
    func writeLogs(_ messageList: [Libbox.LogEntry]) {}
    func writeStatus(_ message: Libbox.StatusMessage) {
        let defaults = SharedStore.defaults
        defaults.set(message.trafficAvailable, forKey: "vpnTrafficAvailable")
        defaults.set(message.trafficAvailable ? message.uplink : 0, forKey: "vpnUplinkSpeed")
        defaults.set(message.trafficAvailable ? message.downlink : 0, forKey: "vpnDownlinkSpeed")
        defaults.set(message.uplinkTotal, forKey: "vpnUplinkTotal")
        defaults.set(message.downlinkTotal, forKey: "vpnDownlinkTotal")
    }
    func writeGroups(_ groups: [Libbox.OutboundGroup]) {}
    func writeOutbounds(_ message: [Libbox.OutboundGroupItem]) {}
    func initializeClashMode(_ modeList: [String], _ currentMode: String) {}
    func updateClashMode(_ newMode: String) {}
    func writeConnectionEvents(_ events: ConnectionEvents?) {}

    private func tunnelError(_ text: String) -> NSError {
        NSError(domain: "A4VPN.PacketTunnel", code: 1, userInfo: [NSLocalizedDescriptionKey: text])
    }
}
