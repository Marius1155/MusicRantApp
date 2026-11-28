package app.musicrant.core.platform

import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

actual fun shareExternally(text: String) {
    var top: UIViewController = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
    while (true) top = top.presentedViewController ?: break
    val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    // iPad presents it as a popover, which needs an anchor or UIKit throws.
    sheet.popoverPresentationController?.sourceView = top.view
    top.presentViewController(sheet, animated = true, completion = null)
}
