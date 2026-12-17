import Foundation

struct A4Server: Identifiable, Hashable, Decodable {
    let id: String
    let name: String
    let plan: String
    let countryCode: String
    let flag: String?
    let flagURL: URL?
    let enabled: Bool
    let outbound: [String: JSONValue]
    var isVIP: Bool { plan.lowercased() == "vip" }
    var emoji: String {
        guard let flag, !flag.isEmpty else { return CountryFlags.emoji(countryCode) }
        return flag.range(of: "^[A-Za-z]{2}$", options: .regularExpression) != nil ? CountryFlags.emoji(flag) : flag
    }
    var coreOutbound: [String: JSONValue] {
        var result = outbound
        let protocolName: String
        if case .string(let type)? = outbound["type"] { protocolName = type }
        else if case .string(let type)? = outbound["protocol"] { protocolName = type.lowercased() }
        else { protocolName = "vless" }
        result["type"] = .string(protocolName)
        result["tag"] = .string("proxy")
        for key in ["id", "name", "plan", "accessTier", "country_code", "countryCode", "flag", "flag_url", "enabled", "protocol"] { result.removeValue(forKey: key) }
        return result
    }

    enum CodingKeys: String, CodingKey { case id, name, plan, accessTier, countryCode = "country_code", flag, flagURL = "flag_url", enabled, outbound }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let out = (try? c.decode([String: JSONValue].self, forKey: .outbound)) ?? [:]
        let name = (try? c.decode(String.self, forKey: .name)) ?? (try? c.decode(String.self, forKey: .id)) ?? "Server"
        self.name = name
        id = (try? c.decode(String.self, forKey: .id)) ?? name
        plan = (try? c.decode(String.self, forKey: .plan)) ?? (try? c.decode(String.self, forKey: .accessTier)) ?? "Free"
        let explicit = (try? c.decode(String.self, forKey: .countryCode)) ?? ""
        countryCode = CountryFlags.detect(explicit: explicit, text: name + " " + ((try? c.decode(String.self, forKey: .flag)) ?? ""))
        flag = try? c.decode(String.self, forKey: .flag)
        flagURL = URL(string: (try? c.decode(String.self, forKey: .flagURL)) ?? "")
        enabled = (try? c.decode(Bool.self, forKey: .enabled)) ?? true
        if out.isEmpty {
            let all = try decoder.container(keyedBy: AnyServerKey.self)
            var flattened: [String: JSONValue] = [:]
            for key in all.allKeys {
                if let value = try? all.decode(JSONValue.self, forKey: key) { flattened[key.stringValue] = value }
            }
            outbound = flattened
        } else {
            outbound = out
        }
    }
}

private struct AnyServerKey: CodingKey {
    let stringValue: String
    var intValue: Int? { nil }
    init?(stringValue: String) { self.stringValue = stringValue }
    init?(intValue: Int) { return nil }
}

enum JSONValue: Codable, Hashable {
    case string(String), number(Double), bool(Bool), object([String: JSONValue]), array([JSONValue]), null
    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null } else if let b = try? c.decode(Bool.self) { self = .bool(b) } else if let n = try? c.decode(Double.self) { self = .number(n) } else if let s = try? c.decode(String.self) { self = .string(s) } else if let a = try? c.decode([JSONValue].self) { self = .array(a) } else { self = .object((try? c.decode([String: JSONValue].self)) ?? [:]) }
    }
    func encode(to encoder: Encoder) throws { var c = encoder.singleValueContainer(); switch self { case .string(let v): try c.encode(v); case .number(let v): try c.encode(v); case .bool(let v): try c.encode(v); case .object(let v): try c.encode(v); case .array(let v): try c.encode(v); case .null: try c.encodeNil() } }
}

enum CountryFlags {
    static let names = ["US":"United States", "SG":"Singapore", "JP":"Japan", "NL":"Netherlands", "DE":"Germany", "GB":"United Kingdom", "FR":"France", "CA":"Canada", "AU":"Australia", "HK":"Hong Kong", "KR":"South Korea", "IN":"India", "TH":"Thailand", "MM":"Myanmar", "ID":"Indonesia", "TR":"Turkey", "CH":"Switzerland", "SE":"Sweden"]
    static func detect(explicit: String, text: String) -> String {
        let e = explicit.uppercased().trimmingCharacters(in: .whitespaces)
        if e.range(of: "^[A-Z]{2}$", options: .regularExpression) != nil { return e }
        let t = text.lowercased()
        return names.first(where: { t.contains($0.key.lowercased()) || t.contains($0.value.lowercased()) })?.key ?? ""
    }
    static func emoji(_ code: String) -> String {
        guard code.count == 2, code.allSatisfy({ $0.isASCII && $0.isLetter }) else { return "🌐" }
        return String(String.UnicodeScalarView(code.uppercased().unicodeScalars.map { UnicodeScalar(127397 + $0.value)! }))
    }
}
