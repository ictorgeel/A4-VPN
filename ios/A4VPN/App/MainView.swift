import SwiftUI

struct MainView: View {
    @EnvironmentObject var model: VPNViewModel
    @State private var tab = 0
    private var english: Bool { model.language == "en" }
    var body: some View {
        TabView(selection: $tab) {
            home.tabItem { Label(english ? "Home" : "ပင်မ", systemImage: "house.fill") }.tag(0)
            servers.tabItem { Label(english ? "Servers" : "ဆာဗာ", systemImage: "globe") }.tag(1)
            settings.tabItem { Label(english ? "Settings" : "ဆက်တင်", systemImage: "gearshape.fill") }.tag(2)
        }.tint(Color(red: 0.28, green: 0.78, blue: 0.72)).task { while true { await model.refreshVIP(); try? await Task.sleep(nanoseconds: 60_000_000_000) } }
    }
    private var home: some View { VStack(spacing: 28) {
        HStack { Text("A4 VPN").font(.largeTitle.bold()); Spacer(); Text(model.vipActive ? "VIP" : "FREE").padding(.horizontal,16).padding(.vertical,8).background(model.vipActive ? .yellow.opacity(0.25) : .gray.opacity(0.15), in: Capsule()) }
        Spacer(); Text(model.connected ? (english ? "CONNECTED" : "ချိတ်ဆက်ထားသည်") : model.connecting ? (english ? "CONNECTING" : "ချိတ်ဆက်နေသည်") : (english ? "DISCONNECTED" : "မချိတ်ဆက်ရသေးပါ")).font(.headline).foregroundColor(model.connected ? .green : .gray)
        Button { model.toggleVPN() } label: { Image(systemName: model.connected ? "power" : "power").font(.system(size: 46, weight: .semibold)).foregroundStyle(.white).frame(width: 148, height: 148).background(model.connected ? .green : Color(red:0.12,green:0.55,blue:0.57), in: Circle()) }.disabled(model.connecting)
        Text(model.connected ? (model.selected?.name ?? "A4 VPN") : "A4 VPN").font(.title2.bold())
        if model.connected {
            TimelineView(.periodic(from: .now, by: 1)) { context in
                let start = SharedStore.defaults.object(forKey: "vpnConnectedAt") as? Date ?? context.date
                let elapsed = max(0, Int(context.date.timeIntervalSince(start)))
                Text(String(format: "%02d:%02d:%02d", elapsed / 3600, (elapsed / 60) % 60, elapsed % 60))
                    .font(.system(.title3, design: .monospaced).weight(.semibold))
                    .foregroundStyle(.secondary)
                    .accessibilityLabel(english ? "Connection duration" : "ချိတ်ဆက်ချိန်")
                if SharedStore.defaults.bool(forKey: "vpnTrafficAvailable") {
                    let up = Int64(SharedStore.defaults.integer(forKey: "vpnUplinkSpeed"))
                    let down = Int64(SharedStore.defaults.integer(forKey: "vpnDownlinkSpeed"))
                    let upTotal = Int64(SharedStore.defaults.integer(forKey: "vpnUplinkTotal"))
                    let downTotal = Int64(SharedStore.defaults.integer(forKey: "vpnDownlinkTotal"))
                    HStack(spacing: 22) {
                        VStack(alignment: .leading, spacing: 3) {
                            Label(formatRate(down), systemImage: "arrow.down")
                            Text((english ? "Downloaded " : "ဒေါင်းလုဒ် ") + formatBytes(downTotal)).font(.caption2)
                        }
                        VStack(alignment: .leading, spacing: 3) {
                            Label(formatRate(up), systemImage: "arrow.up")
                            Text((english ? "Uploaded " : "အပ်လုဒ် ") + formatBytes(upTotal)).font(.caption2)
                        }
                    }
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(.secondary)
                    .padding(.top, 4)
                }
            }
        }
        Spacer(); Text(model.message).font(.footnote).foregroundStyle(.secondary)
    }.padding(24).frame(maxWidth: .infinity,maxHeight: .infinity) }
    private var servers: some View { List {
        serverSection(title: english ? "FREE SERVERS" : "အခမဲ့ ဆာဗာများ", values: model.servers.filter{ !$0.isVIP })
        serverSection(title: english ? "VIP SERVERS" : "VIP ဆာဗာများ", values: model.servers.filter{ $0.isVIP })
    }.refreshable { await model.refreshCatalog() }.navigationTitle(english ? "Servers" : "ဆာဗာများ") }
    @ViewBuilder private func serverFlag(_ server: A4Server) -> some View {
        if let url = server.flagURL { AsyncImage(url: url) { image in image.resizable().scaledToFill() } placeholder: { Text(server.emoji) }.frame(width: 38, height: 28).clipShape(RoundedRectangle(cornerRadius: 5)) }
        else { Text(server.emoji).font(.largeTitle) }
    }
    @ViewBuilder private func serverSection(title: String, values: [A4Server]) -> some View { Section(title) { ForEach(values) { server in Button { model.select(server) } label: { HStack(spacing:14) { serverFlag(server); VStack(alignment:.leading,spacing:4) { Text(server.name).font(.headline); Text(server.countryCode.isEmpty ? "Region" : server.countryCode).font(.caption).foregroundStyle(.secondary) }; Spacer(); if server.isVIP { Image(systemName:"crown.fill").foregroundStyle(.orange) }; if model.selectedID == server.id { Image(systemName:"checkmark.circle.fill").foregroundStyle(.teal) } } }.disabled(model.connected || model.connecting || (server.isVIP && !model.vipActive)) } } }
    private var settings: some View { Form {
        Section(english ? "Preferences" : "အပြင်အဆင်") { Toggle(english ? "Dark theme" : "အမှောင်အပြင်အဆင်", isOn: $model.dark).onChange(of:model.dark) { SharedStore.defaults.set($0, forKey:"darkTheme") }; Picker(english ? "Language" : "ဘာသာစကား", selection:$model.language) { Text("မြန်မာ").tag("my"); Text("English").tag("en") }.onChange(of:model.language) { SharedStore.defaults.set($0,forKey:"language") } }
        Section(english ? "VIP access" : "VIP အသုံးပြုခွင့်") { Text(model.vipActive ? (english ? "VIP active" : "VIP အသုံးပြုခွင့်ရှိသည်") : (english ? "VIP inactive" : "VIP မရှိပါ")); Button(english ? "Refresh VIP status" : "VIP ပြန်စစ်ရန်") { Task { await model.refreshVIP() } } }
        Section(english ? "Device" : "စက်ပစ္စည်း") { Text(DeviceIdentity.id).font(.caption.monospaced()) }
        Link("Telegram · @a4vpn_official", destination: URL(string:"https://t.me/a4vpn_official")!)
    }.navigationTitle(english ? "Settings" : "ဆက်တင်များ") }

    private func formatRate(_ bytesPerSecond: Int64) -> String {
        ByteCountFormatStyle().format(Int64(max(0, bytesPerSecond))) + "/s"
    }
    private func formatBytes(_ bytes: Int64) -> String {
        ByteCountFormatStyle().format(Int64(max(0, bytes)))
    }
}
