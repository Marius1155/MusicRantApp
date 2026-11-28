package app.musicrant.core.ads

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.experimental.ExperimentalNativeApi

actual object Ads {
    private val _ready = MutableStateFlow(false)
    actual val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    actual val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private var started = false

    actual fun start() {
        if (started) return
        val bridge = adsBridge ?: return
        started = true
        bridge.start(object : AdsStartListener {
            override fun onReady() { _ready.value = true }
            override fun onPrivacyOptionsRequired(required: Boolean) { _privacyOptionsRequired.value = required }
        })
    }

    actual fun showPrivacyOptions() {
        adsBridge?.showPrivacyOptions()
    }

    @OptIn(ExperimentalNativeApi::class)
    internal val nativeUnitId: String
        get() = if (Platform.isDebugBinary || AdUnitIds.IOS_NATIVE.isBlank()) AdUnitIds.IOS_TEST_NATIVE
        else AdUnitIds.IOS_NATIVE
}

@Composable
actual fun NativeAdSlot(slotKey: String, modifier: Modifier) {
    val bridge = adsBridge ?: return
    val colors = MaterialTheme.colorScheme
    val style = NativeAdStyle(
        text = colors.onSurface.argb(),
        muted = colors.onSurfaceVariant.argb(),
        accent = colors.primary.argb(),
        badgeFill = colors.onSurface.copy(alpha = 0.08f).argb(),
        divider = colors.outlineVariant.argb(),
    )
    // Native views don't size themselves inside Compose; the Swift side measures its layout at
    // the width it's given and reports the height here.
    val adHeight = remember(slotKey) { mutableDoubleStateOf(0.0) }
    val listener = remember(slotKey) {
        object : NativeAdViewListener {
            override fun onHeightChanged(height: Double) { adHeight.value = height }
        }
    }
    UIKitView(
        factory = { bridge.makeNativeAdView(slotKey, Ads.nativeUnitId, style, listener) },
        modifier = modifier.fillMaxWidth().height(adHeight.value.dp),
        update = { bridge.restyle(it, style) },
    )
}

private fun Color.argb(): Long = toArgb().toLong() and 0xFFFFFFFFL
