package app.musicrant.core.platform

import android.app.Activity
import java.lang.ref.WeakReference

/**
 * Holds the foreground Activity so Credential Manager can present its UI.
 * MainActivity registers/clears itself in its lifecycle callbacks.
 */
object ActivityProvider {
    private var ref: WeakReference<Activity> = WeakReference(null)

    var current: Activity?
        get() = ref.get()
        set(value) {
            ref = WeakReference(value)
            if (value != null) appContext = value.applicationContext
        }

    /** The application context, kept once any activity has registered (it outlives them). */
    var appContext: android.content.Context? = null
        private set
}
