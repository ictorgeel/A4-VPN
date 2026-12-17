import Foundation
import NetworkExtension

final class PacketTunnelProvider: NEPacketTunnelProvider {
    private var libboxBridge: A4LibboxBridge?

    override func startTunnel(options: [String: NSObject]?, completionHandler: @escaping (Error?) -> Void) {
        guard let config = (protocolConfiguration as? NETunnelProviderProtocol)?.providerConfiguration?["configContent"] as? String,
              !config.isEmpty else {
            completionHandler(tunnelError("Missing server configuration"))
            return
        }

        let bridge = A4LibboxBridge()
        if let message = bridge.start(provider: self, config: config) {
            bridge.stop()
            completionHandler(tunnelError(message))
            return
        }
        libboxBridge = bridge
        completionHandler(nil)
    }

    override func stopTunnel(with reason: NEProviderStopReason, completionHandler: @escaping () -> Void) {
        libboxBridge?.stop()
        libboxBridge = nil
        completionHandler()
    }

    private func tunnelError(_ message: String) -> NSError {
        NSError(domain: "A4VPN.PacketTunnel", code: 1, userInfo: [NSLocalizedDescriptionKey: message])
    }
}
