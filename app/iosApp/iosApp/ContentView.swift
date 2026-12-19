import Dispatch
import UIKit
import SwiftUI
import Shared

// The bridge is created by SwiftUI and Kotlin calls it on Dispatchers.Main.
private final class UIKitAlternateIconBridge: NSObject, IosAlternateIconBridge {
    private struct Completion: @unchecked Sendable {
        // Invoked once, on the main actor, even if UIKit completes on a different queue.
        let callback: IosIconChangeCompletion
    }

    func supportsIconChoices() -> Bool {
        MainActor.assumeIsolated { UIApplication.shared.supportsAlternateIcons }
    }

    func currentIconName() -> String? {
        MainActor.assumeIsolated { UIApplication.shared.alternateIconName }
    }

    func applyIcon(name: String?, completion: IosIconChangeCompletion) {
        let result = Completion(callback: completion)
        MainActor.assumeIsolated {
            let application = UIApplication.shared
            guard application.supportsAlternateIcons else {
                result.callback.complete(success: false)
                return
            }
            application.setAlternateIconName(name) { error in
                let success = error == nil
                DispatchQueue.main.async {
                    result.callback.complete(success: success)
                }
            }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Self.Context) -> UIViewController {
        MainViewControllerKt.MainViewController(iconBridge: UIKitAlternateIconBridge())
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea()
    }
}
