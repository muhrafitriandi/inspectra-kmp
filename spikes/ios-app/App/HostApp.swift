import HostKit
import SwiftUI

@main
struct HostApp: App {
    init() { DevToolsKt.startDevTools() }

    var body: some Scene {
        WindowGroup {
            if ProcessInfo.processInfo.arguments.contains("-swiftui") { NativeView() } else { ComposeView().ignoresSafeArea() }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let controller = HostKt.hostViewController()
        return controller
    }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

/// A host without any Compose UI, to prove that the button doesn't need one.
struct NativeView: View {
    @State private var taps = 0
    @State private var text = ""
    @State private var alert = false
    var body: some View {
        VStack {
            Text("Taps: \(taps)")
            Button("Tap host") { taps += 1 }
            TextField("Name", text: $text).accessibilityIdentifier("host.field")
            Text("Typed: \(text)")
            Button("Show dialog") { alert = true }
            Spacer()
        }
        .alert("Host dialog", isPresented: $alert) { Button("Close dialog") {} }
    }
}
