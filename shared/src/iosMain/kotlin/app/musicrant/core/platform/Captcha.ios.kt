package app.musicrant.core.platform

import app.musicrant.core.AppConfig
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIModalPresentationOverFullScreen
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.WebKit.WKScriptMessage
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * Presents the hCaptcha widget in a modally-presented WKWebView.
 *
 * Same page as Android, including the staging: the controller is presented clear and
 * unanimated because the WebView must be on screen to load at all, and the scrim fades in only
 * once the page reports a challenge. A passive solve comes and goes invisibly.
 *
 * The only real difference from Android is the bridge, which arrives through a
 * WKScriptMessageHandler rather than a Javascript interface. The token is verified
 * server-side regardless, so nothing here is trusted.
 */
@OptIn(ExperimentalForeignApi::class)
actual suspend fun solveCaptcha(siteKey: String): CaptchaResult = withContext(Dispatchers.Main) {
    val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        ?: return@withContext CaptchaResult.Failed("No presented view controller.")

    // Explicit type: the early `return@withContext CaptchaResult.Failed(...)` above
    // otherwise narrows inference to that subtype and resume() stops accepting a
    // plain CaptchaResult.
    suspendCancellableCoroutine<CaptchaResult> { cont ->
        val holder = UIViewController(nibName = null, bundle = null)

        fun finish(result: CaptchaResult) {
            if (!cont.isActive) return
            holder.dismissViewControllerAnimated(true, null)
            cont.resume(result)
        }

        // A challenge is actually up, so there is finally something to dim behind it.
        fun reveal() = UIView.animateWithDuration(0.15) {
            holder.view.backgroundColor = UIColor.blackColor.colorWithAlphaComponent(0.6)
        }

        val handler = object : NSObject(), WKScriptMessageHandlerProtocol {
            override fun userContentController(
                userContentController: WKUserContentController,
                didReceiveScriptMessage: WKScriptMessage,
            ) {
                val raw = didReceiveScriptMessage.body as? String ?: return
                val msg = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
                val kind = msg?.get("kind")?.jsonPrimitive?.content
                val value = msg?.get("value")?.jsonPrimitive?.content.orEmpty()
                when (kind) {
                    "opened" -> reveal()
                    "success" -> finish(CaptchaResult.Success(value))
                    "cancelled" -> finish(CaptchaResult.Cancelled)
                    else -> finish(CaptchaResult.Failed(value.ifBlank { "Challenge failed." }))
                }
            }
        }

        val config = WKWebViewConfiguration().apply {
            userContentController.addScriptMessageHandler(handler, name = "MusicRantCaptcha")
        }
        val web = WKWebView(frame = holder.view.bounds, configuration = config).apply {
            setOpaque(false)
            backgroundColor = UIColor.clearColor
        }
        // Same reason as Android: the API origin, not an opaque data: origin, so the site
        // key's domain allow-list matches.
        web.loadHTMLString(captchaHtml(siteKey), baseURL = NSURL(string = AppConfig.BASE_URL))

        holder.view.backgroundColor = UIColor.clearColor   // until reveal()
        holder.view.addSubview(web)
        holder.modalPresentationStyle = UIModalPresentationOverFullScreen
        // Unanimated: there is nothing to see yet, and a passive solve can finish inside the
        // transition - dismissing mid-present is what produces UIKit's "unbalanced calls" mess.
        root.presentViewController(holder, animated = false, completion = null)

        cont.invokeOnCancellation { holder.dismissViewControllerAnimated(false, null) }
    }
}
