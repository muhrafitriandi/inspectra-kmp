import TestHostKit
import SwiftUI

@main
struct TestHost: App {
    private let arguments = ProcessInfo.processInfo.arguments

    init() { TestHostKt.startInspectra() }

    var body: some Scene {
        WindowGroup {
            if arguments.contains("-diagnostics") {
                DiagnosticsView()
            } else if arguments.contains("-swiftui") {
                NativeView()
            } else {
                ComposeView().ignoresSafeArea()
            }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { TestHostKt.composeViewController() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

/// An app screen without any Compose UI: the button doesn't need one.
struct NativeView: View {
    @State private var taps = 0
    @State private var text = ""
    @State private var alert = false
    var body: some View {
        VStack {
            Text("Taps: \(taps)")
            Button("Tap screen") { taps += 1 }
            TextField("Name", text: $text).accessibilityIdentifier("test.field")
            Text("Typed: \(text)")
            Button("Show dialog") { alert = true }
            Spacer()
        }
        .alert("Test dialog", isPresented: $alert) { Button("Close dialog") {} }
    }
}
