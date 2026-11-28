package app.musicrant.core.platform

/** Outcome of presenting the signup challenge. */
sealed interface CaptchaResult {
    /** Solved; [token] goes to the server, which verifies it with hCaptcha. */
    data class Success(val token: String) : CaptchaResult

    /** The user dismissed the challenge. Not an error - don't show them one. */
    data object Cancelled : CaptchaResult

    /** The widget itself failed to load or errored. */
    data class Failed(val message: String) : CaptchaResult
}

/**
 * Present an hCaptcha challenge and return its token.
 *
 * Hosted in a platform WebView rather than hCaptcha's native SDKs: those would need a Gradle
 * dependency on Android and an SPM/CocoaPods one in Xcode, and the widget is the same either
 * way. The page is built locally (see captchaHtml) and served from the API's origin so the
 * site key's domain allow-list matches.
 *
 * The widget is invisible and the site key is set to a passive difficulty, so the common case
 * draws nothing: the host presents a fully transparent window and only dims it once the page
 * reports that hCaptcha has actually put a challenge up. Signup must not flash a grey veil at
 * everyone for a check almost nobody sees.
 *
 * Only called when /app-config supplies a non-empty site key; an empty key means the server
 * has no secret configured and won't check a token anyway.
 */
expect suspend fun solveCaptcha(siteKey: String): CaptchaResult

/**
 * The page hosting the widget. `hl` is left to hCaptcha so it follows the device language.
 *
 * The callbacks post back through a bridge each platform installs under the same name, so
 * this HTML is shared: Android via addJavascriptInterface, iOS via a WKScriptMessageHandler.
 */
fun captchaHtml(siteKey: String): String = """
<!doctype html>
<html>
  <head>
    <meta name="viewport" content="width=device-width, initial-scale=1, user-scalable=no">
    <script src="https://js.hcaptcha.com/1/api.js?render=explicit" async defer></script>
    <style>
      html,body{margin:0;height:100%;background:transparent}
      #box{display:flex;align-items:center;justify-content:center;height:100%}
      /* The invisible widget still draws an attribution badge into its container, and the
         host window is transparent until a challenge opens - so the badge would be the only
         thing on an otherwise empty screen. Hidden with opacity rather than display:none,
         which hCaptcha treats as a concealed container. The notice it stands for is on the
         signup screen instead. The challenge itself is appended to body, not here, so it is
         unaffected. */
      #widget{opacity:0;pointer-events:none}
    </style>
  </head>
  <body>
    <div id="box"><div id="widget"></div></div>
    <script>
      function post(kind, value) {
        try { MusicRantCaptcha.postMessage(JSON.stringify({kind: kind, value: value})); }
        catch (e) { window.webkit.messageHandlers.MusicRantCaptcha.postMessage(
                      JSON.stringify({kind: kind, value: value})); }
      }
      window.onload = function () {
        if (!window.hcaptcha) { post('failed', 'widget did not load'); return; }
        hcaptcha.render('widget', {
          sitekey: '$siteKey',
          // Invisible: execute() below is the invisible-widget entry point, and at a passive
          // difficulty most solves never draw anything. A default-size widget would render a
          // checkbox and then get an overlay thrown on top of it.
          size: 'invisible',
          callback: function (t) { post('success', t); },
          // Only fires when hCaptcha decides this visitor has to prove something. Until then
          // the host keeps its window fully transparent, so a passive pass shows no UI at all.
          'open-callback': function () { post('opened', ''); },
          'error-callback': function (e) { post('failed', String(e)); },
          'expired-callback': function () { post('failed', 'expired'); },
          'chalexpired-callback': function () { post('failed', 'expired'); },
          'close-callback': function () { post('cancelled', ''); }
        });
        hcaptcha.execute();
      };
    </script>
  </body>
</html>
"""
