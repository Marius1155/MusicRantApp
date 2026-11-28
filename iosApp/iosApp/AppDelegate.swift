import FirebaseCore
import FirebaseMessaging
import Shared
import UIKit
import UserNotifications

/// Wires up Firebase Cloud Messaging: requests notification permission, registers with APNs,
/// and forwards the FCM registration token to the shared PushController for upload. Firebase's
/// method swizzling (on by default) maps the APNs token to an FCM token automatically.
class AppDelegate: NSObject, UIApplicationDelegate, MessagingDelegate, UNUserNotificationCenterDelegate {

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        FirebaseApp.configure()
        Messaging.messaging().delegate = self
        UNUserNotificationCenter.current().delegate = self
        requestAuthorization(application)
        return true
    }

    private func requestAuthorization(_ application: UIApplication) {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
            guard granted else { return }
            DispatchQueue.main.async {
                application.registerForRemoteNotifications()
            }
        }
    }

    func application(_ application: UIApplication,
                     didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Messaging.messaging().apnsToken = deviceToken
    }

    func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        guard let token = fcmToken else { return }
        PushBridgeKt.onPushTokenReceived(token: token)
    }

    // Keep the realtime socket open only while foregrounded; closing it in the background lets
    // the server's presence key expire so it sends a push instead.
    func applicationDidBecomeActive(_ application: UIApplication) {
        AppLifecycleKt.onAppForeground()
    }

    func applicationDidEnterBackground(_ application: UIApplication) {
        AppLifecycleKt.onAppBackground()
    }

    // A push while the app is open becomes the app's own in-app banner (the same one live
    // events use) rather than a system notification on top of it.
    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        let content = notification.request.content
        var data: [String: String] = [:]
        for (key, value) in content.userInfo {
            if let k = key as? String, let v = value as? String { data[k] = v }
        }
        InAppNotifications.shared.fromPush(title: content.title, body: content.body, data: data)
        completionHandler([])
    }

    // A tapped notification: route to its target in-app.
    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        var data: [String: String] = [:]
        for (key, value) in response.notification.request.content.userInfo {
            if let k = key as? String, let v = value as? String { data[k] = v }
        }
        PushNavigation.shared.handle(data: data)
        completionHandler()
    }
}
