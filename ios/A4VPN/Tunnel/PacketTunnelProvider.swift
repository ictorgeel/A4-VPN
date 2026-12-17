import NetworkExtension
import Foundation

/// Native Packet Tunnel entry point. Its Libbox service bridge is intentionally a separate
/// required component: the official Go source build is produced by the macOS workflow.
final class PacketTunnelProvider: NEPacketTunnelProvider {
    override func startTunnel(options: [String : NSObject]?, completionHandler: @escaping (Error?) -> Void) {
        guard let config = (protocolConfiguration as? NETunnelProviderProtocol)?.providerConfiguration?["configContent"] as? String, !config.isEmpty else {
            completionHandler(NSError(domain: "A4VPN", code: 1, userInfo: [NSLocalizedDescriptionKey: "Missing server configuration"]))
            return
        }
        // Fail closed until the pinned Libbox XCFramework integration is present and verified.
        // Do not install a fake/default route or claim that traffic is protected.
        completionHandler(NSError(domain: "A4VPN", code: 2, userInfo: [NSLocalizedDescriptionKey: "Libbox packet tunnel bridge is not yet linked. This build cannot protect network traffic."]))
    }
    override func stopTunnel(with reason: NEProviderStopReason, completionHandler: @escaping () -> Void) { completionHandler() }
}
