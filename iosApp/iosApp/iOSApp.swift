import SwiftUI
import GoogleSignIn
import Shared

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate

    init() {
        KoinIosKt.doInitKoinIos(socialBridge: IosSocialBridge())
        AdsBridgeKt.installAdsBridge(bridge: IosAdsBridge())
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                // Universal links (https://musicrant.app/posts/123) and musicrant:// both land
                // here; anything that isn't ours is Google Sign-In's callback.
                .onOpenURL { url in
                    if !DeepLinks.shared.handle(url: url.absoluteString) {
                        GIDSignIn.sharedInstance.handle(url)
                    }
                }
        }
    }
}
