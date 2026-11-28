package app.musicrant.core.platform

import android.annotation.SuppressLint
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import app.musicrant.core.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume

/** How far to dim the app behind a challenge that is actually on screen. */
private const val SCRIM = 0.6f

/**
 * Presents the hCaptcha widget in a dialog-hosted WebView.
 *
 * The dialog goes up before the page has decided anything, because the WebView has to be
 * attached to load at all - so it starts fully transparent and only dims once the page says a
 * challenge is on screen. A passive solve therefore shows nothing.
 *
 * JavaScript is enabled deliberately and only here: the page is our own HTML, and the widget
 * cannot work without it. The bridge only ever accepts a small JSON message, and the result
 * is still verified server-side, so a forged token buys nothing.
 */
@SuppressLint("SetJavaScriptEnabled")
actual suspend fun solveCaptcha(siteKey: String): CaptchaResult = withContext(Dispatchers.Main) {
    val activity = ActivityProvider.current
        ?: return@withContext CaptchaResult.Failed("No foreground activity.")

    // Explicit type: the early `return@withContext CaptchaResult.Failed(...)` above
    // otherwise narrows inference to that subtype and resume() stops accepting a
    // plain CaptchaResult.
    suspendCancellableCoroutine<CaptchaResult> { cont ->
        var dialog: Dialog? = null

        fun finish(result: CaptchaResult) {
            if (!cont.isActive) return
            dialog?.dismiss()
            cont.resume(result)
        }

        // hCaptcha decided this visitor has to prove something. Now, and only now, is there
        // anything worth dimming behind - and only now is a tap outside a deliberate dismissal
        // rather than a stray one at an invisible window.
        fun reveal() {
            dialog?.window?.apply {
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setDimAmount(SCRIM)
            }
            dialog?.setCanceledOnTouchOutside(true)
        }

        val web = WebView(activity).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            setBackgroundColor(Color.TRANSPARENT)
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView?, errorCode: Int, description: String?, failingUrl: String?
                ) {
                    finish(CaptchaResult.Failed(description ?: "Could not load the challenge."))
                }
            }
            addJavascriptInterface(object {
                @JavascriptInterface
                fun postMessage(raw: String) {
                    val msg = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
                    val kind = msg?.get("kind")?.jsonPrimitive?.content
                    val value = msg?.get("value")?.jsonPrimitive?.content.orEmpty()
                    // Back to the main thread: the bridge runs on a WebView worker thread.
                    post {
                        when (kind) {
                            "opened" -> reveal()
                            "success" -> finish(CaptchaResult.Success(value))
                            "cancelled" -> finish(CaptchaResult.Cancelled)
                            else -> finish(
                                CaptchaResult.Failed(value.ifBlank { "Challenge failed." })
                            )
                        }
                    }
                }
            }, "MusicRantCaptcha")
        }

        // Loaded against the API origin so it matches the site key's domain allow-list;
        // a plain data: URL would be an opaque origin and hCaptcha would refuse to render.
        web.loadDataWithBaseURL(
            AppConfig.BASE_URL, captchaHtml(siteKey), "text/html", "utf-8", null
        )

        dialog = Dialog(activity).apply {
            setContentView(web)
            window?.apply {
                setLayout(MATCH_PARENT, MATCH_PARENT)   // room for the challenge to lay out
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                // A Dialog dims the activity behind it by default, which would be the one
                // thing a passive solve does show. Off until reveal().
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
            setCanceledOnTouchOutside(false)
            setOnCancelListener { finish(CaptchaResult.Cancelled) }   // back button / outside tap
            show()
        }

        cont.invokeOnCancellation { activity.runOnUiThread { dialog?.dismiss() } }
    }
}
