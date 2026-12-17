import Foundation
import Libbox
import Network
import NetworkExtension

/// iOS PlatformInterface bridge. The TUN is the file descriptor owned by Apple's
/// NEPacketTunnelFlow; Libbox configures its network settings before using that FD.
final class A4LibboxPlatform: PlatformInterface {
    private weak var tunnel: PacketTunnelProvider?
    private var networkSettings: NEPacketTunnelNetworkSettings?
    private let monitor = NWPathMonitor()
    private let monitorQueue = DispatchQueue(label: "com.a4vpn.packet-tunnel.path")

    init(_ tunnel: PacketTunnelProvider) { self.tunnel = tunnel }

    func openTun(_ options: TunOptions) throws -> Int32 {
        guard let tunnel else { throw error("Tunnel provider is unavailable") }
        let settings = NEPacketTunnelNetworkSettings(tunnelRemoteAddress: "127.0.0.1")
        settings.mtu = NSNumber(value: options.mtu)

        let v4 = options.inet4Address
        let v6 = options.inet6Address
        if !v4.isEmpty {
            let value = NEIPv4Settings(addresses: v4.map(\.address), subnetMasks: v4.map(\.mask))
            if options.autoRoute {
                let routes = options.inet4RouteAddress
                value.includedRoutes = routes.isEmpty ? [NEIPv4Route.default()] : routes.map { NEIPv4Route(destinationAddress: $0.address, subnetMask: $0.mask) }
                value.excludedRoutes = options.inet4RouteExcludeAddress.map { NEIPv4Route(destinationAddress: $0.address, subnetMask: $0.mask) }
            }
            settings.ipv4Settings = value
        }
        if !v6.isEmpty {
            let value = NEIPv6Settings(addresses: v6.map(\.address), networkPrefixLengths: v6.map { NSNumber(value: $0.prefix) })
            if options.autoRoute {
                let routes = options.inet6RouteAddress
                value.includedRoutes = routes.isEmpty ? [NEIPv6Route.default()] : routes.map { NEIPv6Route(destinationAddress: $0.address, networkPrefixLength: NSNumber(value: $0.prefix)) }
                value.excludedRoutes = options.inet6RouteExcludeAddress.map { NEIPv6Route(destinationAddress: $0.address, networkPrefixLength: NSNumber(value: $0.prefix)) }
            }
            settings.ipv6Settings = value
        }
        if !options.dnsServerAddress.isEmpty {
            settings.dnsSettings = NEDNSSettings(servers: options.dnsServerAddress)
        }

        let semaphore = DispatchSemaphore(value: 0)
        var applyError: Error?
        tunnel.setTunnelNetworkSettings(settings) { error in applyError = error; semaphore.signal() }
        semaphore.wait()
        if let applyError { throw applyError }
        networkSettings = settings

        guard let fd = tunnel.packetFlow.value(forKeyPath: "socket.fileDescriptor") as? Int32, fd >= 0 else {
            throw error("iOS did not expose the packet-flow file descriptor")
        }
        return fd
    }

    func usePlatformAutoDetectInterfaceControl() -> Bool { false }
    func autoDetectInterfaceControl(_ fd: Int32) throws {}
    func findConnectionOwner(_ ipProtocol: Int32, _ sourceAddress: String, _ sourcePort: Int32, _ destinationAddress: String, _ destinationPort: Int32) throws -> ConnectionOwner { throw error("Connection-owner lookup is unavailable on iOS") }
    func localDNSTransport() -> (any LocalDNSTransport)? { nil }

    func startDefaultInterfaceMonitor(_ listener: InterfaceUpdateListenerRef?) throws {
        guard let listener else { return }
        monitor.pathUpdateHandler = { path in
            guard path.status == .satisfied, let iface = path.availableInterfaces.first else {
                listener.updateDefaultInterface("", -1, false, false)
                listener.updateNetworkPath("unsatisfied")
                return
            }
            listener.updateNetworkPath("satisfied")
            listener.updateDefaultInterface(iface.name, Int32(iface.index), path.isExpensive, path.isConstrained)
        }
        monitor.start(queue: monitorQueue)
    }
    func closeDefaultInterfaceMonitor(_ listener: InterfaceUpdateListenerRef?) throws { monitor.cancel() }
    func getInterfaces() throws -> [NetworkInterface] { [] }
    func underNetworkExtension() -> Bool { true }
    func includeAllNetworks() -> Bool { tunnel?.protocolConfiguration.includeAllNetworks ?? false }
    func readWIFIState() -> WIFIState { WIFIState(ssid: "", bssid: "") }
    func clearDNSCache() {}
    func sendNotification(_ notification: Libbox.Notification) throws {}
    func cancelNotification(_ identifier: String, _ typeID: Int32) throws {}
    func startNeighborMonitor(_ listener: NeighborUpdateListenerRef?) throws {}
    func closeNeighborMonitor(_ listener: NeighborUpdateListenerRef?) throws {}
    func registerMyInterface(_ name: String) {}
    func usePlatformShell() -> Bool { false }
    func checkPlatformShell() throws { throw error("Platform shell is unavailable on iOS") }
    func openShellSession(_ user: PlatformUser, _ command: String, _ environ: [String], _ term: String, _ rows: Int32, _ cols: Int32) throws -> (any ShellSession)? { throw error("Platform shell is unavailable on iOS") }
    func lookupUser(_ username: String) throws -> PlatformUser { throw error("User lookup is unavailable on iOS") }
    func lookupSFTPServer() throws -> String { throw error("SFTP is unavailable on iOS") }
    func readSystemSSHHostKey() throws -> String { throw error("SSH agent is unavailable on iOS") }
    func tailscaleHostname() -> String { "iOS" }
    func usePlatformBridge() -> Bool { false }
    func createBridge(_ options: BridgeOptions) throws -> (any BridgeSession)? { throw error("Platform bridge is unavailable on iOS") }

    private func error(_ message: String) -> NSError {
        NSError(domain: "A4VPN.Libbox", code: 1, userInfo: [NSLocalizedDescriptionKey: message])
    }
}
