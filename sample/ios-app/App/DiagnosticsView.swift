import SwiftUI
import UIKit

/// For the tests: opens and closes iPad windows, and shows how many windows above the app's own are still in memory.
struct DiagnosticsView: View {
    @State private var status = ""
    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        VStack {
            Text(status).accessibilityIdentifier("sample.status")
            Button("New window") { UIApplication.shared.requestSceneSessionActivation(nil, userActivity: nil, options: nil) }
            Button("Close other windows") {
                for scene in UIApplication.shared.connectedScenes where scene.session.persistentIdentifier != Alive.first {
                    UIApplication.shared.requestSceneSessionDestruction(scene.session, options: nil)
                }
            }
            Spacer()
        }
        .onReceive(timer) { _ in status = Alive.look() }
    }
}

/// Holds everything weakly, so that looking doesn't keep anything in memory.
private enum Alive {
    static var first: String?
    static let scenes = NSHashTable<AnyObject>.weakObjects()
    private static let windows = NSHashTable<AnyObject>.weakObjects()
    private static let controllers = NSHashTable<AnyObject>.weakObjects()

    static func look() -> String {
        autoreleasepool {
            for case let scene as UIWindowScene in UIApplication.shared.connectedScenes {
                if first == nil { first = scene.session.persistentIdentifier }
                scenes.add(scene)
                for window in scene.windows where window.windowLevel > .alert {
                    windows.add(window)
                    if let controller = window.rootViewController { controllers.add(controller) }
                }
            }
            return "\(scenes.allObjects.count) scenes, \(windows.allObjects.count) windows, \(controllers.allObjects.count) controllers"
        }
    }
}
