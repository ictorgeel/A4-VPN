import Foundation
import UIKit

struct VIPState: Codable { let status: String; let active: Bool; let expiresAt: String? }
final class BackendClient {
    static let shared = BackendClient()
    private let session = URLSession(configuration: .ephemeral)
    func catalog() async throws -> [A4Server] {
        var request = URLRequest(url: SharedStore.serverURL); request.cachePolicy = .reloadIgnoringLocalCacheData; request.timeoutInterval = 18
        let (data, response) = try await session.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
        let object = try JSONSerialization.jsonObject(with: data)
        let list = (object as? [String: Any])?["servers"] ?? object
        let normalized = try JSONSerialization.data(withJSONObject: list)
        let servers = try JSONDecoder().decode([A4Server].self, from: normalized)
        SharedStore.defaults.set(data, forKey: SharedStore.cacheKey)
        return servers
    }
    func cachedCatalog() -> [A4Server] {
        guard let data = SharedStore.defaults.data(forKey: SharedStore.cacheKey) else { return [] }
        let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        let value = object?["servers"] ?? (try? JSONSerialization.jsonObject(with: data))
        guard let value, let normalized = try? JSONSerialization.data(withJSONObject: value) else { return [] }
        return (try? JSONDecoder().decode([A4Server].self, from: normalized)) ?? []
    }
    func checkVIP(selected: A4Server?, connected: Bool) async throws -> VIPState {
        let id = DeviceIdentity.id
        var request = URLRequest(url: SharedStore.apiBase.appendingPathComponent("api/v1/device/status"))
        request.httpMethod = "POST"; request.timeoutInterval = 12
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let info = Bundle.main.infoDictionary
        let body: [String: Any] = ["deviceId": id, "brand": "Apple", "model": UIDevice.current.model, "androidVersion": UIDevice.current.systemVersion, "appVersion": info?["CFBundleShortVersionString"] as? String ?? "1.0", "selectedServerId": selected?.id ?? "", "selectedServerName": selected?.name ?? "", "connectedServerId": connected ? selected?.id ?? "" : "", "connectedServerName": connected ? selected?.name ?? "" : "", "connected": connected]
        request.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, response) = try await session.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
        return try JSONDecoder().decode(VIPState.self, from: data)
    }
}
enum DeviceIdentity {
    static var id: String {
        if let existing = SharedStore.defaults.string(forKey: "a4DeviceID") { return existing }
        let id = UUID().uuidString.lowercased()
        SharedStore.defaults.set(id, forKey: "a4DeviceID")
        return id
    }
}
