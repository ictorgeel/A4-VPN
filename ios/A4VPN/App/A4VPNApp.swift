import SwiftUI

@main struct A4VPNApp: App {
    @StateObject private var model = VPNViewModel()
    var body: some Scene { WindowGroup { MainView().environmentObject(model).preferredColorScheme(model.dark ? .dark : .light) } }
}
