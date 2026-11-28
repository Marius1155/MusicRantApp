package app.musicrant.core.ads

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.musicrant.core.platform.ActivityProvider
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.thread

actual object Ads {
    private val _ready = MutableStateFlow(false)
    actual val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    actual val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private var consentRequested = false
    private var sdkStarted = false

    actual fun start() {
        if (consentRequested) return
        val activity = ActivityProvider.current ?: return
        consentRequested = true
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    _privacyOptionsRequired.value = consent.privacyOptionsRequirementStatus ==
                        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    startSdk(activity, consent)
                }
            },
            {
                // Offline or Google unreachable: try again the next time a feed opens.
                consentRequested = false
                startSdk(activity, consent)
            },
        )
        // Consent given on an earlier launch still holds while the update above is in flight.
        startSdk(activity, consent)
    }

    private fun startSdk(activity: Activity, consent: ConsentInformation) {
        if (sdkStarted || !consent.canRequestAds()) return
        sdkStarted = true
        val app = activity.applicationContext
        // Google asks for initialize() off the main thread; it does disk and network work.
        thread(name = "ads-init") { MobileAds.initialize(app) { _ready.value = true } }
    }

    actual fun showPrivacyOptions() {
        val activity = ActivityProvider.current ?: return
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {}
    }

    internal fun nativeUnitId(context: Context): String {
        val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        return if (debuggable || AdUnitIds.ANDROID_NATIVE.isBlank()) AdUnitIds.ANDROID_TEST_NATIVE
        else AdUnitIds.ANDROID_NATIVE
    }
}

/**
 * Loaded ads by slot, so scrolling away and back shows the same ad instead of requesting a new
 * one. Native ads go stale after an hour, so older ones are replaced. Main thread only.
 */
private object NativeAdStore {
    private const val MAX_AGE_MS = 55 * 60 * 1000L
    private const val RETRY_AFTER_MS = 60 * 1000L
    private const val MAX_KEPT = 12

    private class Slot {
        val ad = MutableStateFlow<NativeAd?>(null)
        var loadedAt = 0L
        var failedAt = 0L
        var loading = false
    }

    // Access-ordered, so the least recently shown slot is the first dropped.
    private val slots = LinkedHashMap<String, Slot>(16, 0.75f, true)

    fun get(context: Context, key: String): StateFlow<NativeAd?> {
        val slot = slots.getOrPut(key) { Slot() }
        val now = SystemClock.elapsedRealtime()
        val stale = slot.ad.value != null && now - slot.loadedAt > MAX_AGE_MS
        val missing = slot.ad.value == null && now - slot.failedAt > RETRY_AFTER_MS
        if ((stale || missing) && !slot.loading) load(context, slot)
        trim()
        return slot.ad
    }

    private fun load(context: Context, slot: Slot) {
        slot.loading = true
        AdLoader.Builder(context, Ads.nativeUnitId(context))
            .forNativeAd { ad ->
                slot.loading = false
                slot.ad.value?.destroy()
                slot.ad.value = ad
                slot.loadedAt = SystemClock.elapsedRealtime()
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    slot.loading = false
                    slot.failedAt = SystemClock.elapsedRealtime()
                }
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder()
                    .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                    .setMediaAspectRatio(NativeAdOptions.NATIVE_MEDIA_ASPECT_RATIO_ANY)
                    .build(),
            )
            .build()
            .loadAd(AdRequest.Builder().build())
    }

    private fun trim() {
        while (slots.size > MAX_KEPT) {
            val eldest = slots.entries.first()
            eldest.value.ad.value?.destroy()
            slots.remove(eldest.key)
        }
    }
}

@Composable
actual fun NativeAdSlot(slotKey: String, modifier: Modifier) {
    val context = LocalContext.current
    val ad by remember(slotKey) { NativeAdStore.get(context, slotKey) }.collectAsState()
    ad?.let { NativeAdPost(it, modifier) }
}

/**
 * The views AdMob tracks taps and impressions on. NativeAdView needs real Android views for
 * each asset, so each one is a ComposeView whose content is drawn with the app's own theme.
 */
private class AdViews(context: Context) {
    val root = NativeAdView(context)
    val content = ComposeView(context)
    val icon = ComposeView(context)
    val headline = ComposeView(context)
    val advertiser = ComposeView(context)
    val body = ComposeView(context)
    val cta = ComposeView(context)
    val media = MediaView(context).apply { setImageScaleType(ImageView.ScaleType.CENTER_CROP) }

    init {
        root.addView(content)
        root.iconView = icon
        root.headlineView = headline
        root.advertiserView = advertiser
        root.bodyView = body
        root.callToActionView = cta
        root.mediaView = media
    }
}

/** A native ad laid out like a [app.musicrant.ui.components.PostCard], marked "Sponsored". */
@Composable
private fun NativeAdPost(ad: NativeAd, modifier: Modifier) {
    val context = LocalContext.current
    val views = remember(ad) { AdViews(context) }
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val mediaRadius = with(LocalDensity.current) { 12.dp.toPx() }

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { views.root },
        update = { root ->
            views.content.setContent {
                MaterialTheme(colorScheme = colors, typography = typography) {
                    AdPostLayout(ad, views, mediaRadius)
                }
            }
            root.setNativeAd(ad)
        },
    )
}

@Composable
private fun AdPostLayout(ad: NativeAd, views: AdViews, mediaRadius: Float) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Asset(views.icon, Modifier.size(40.dp)) {
                AdIcon(ad.icon?.drawable, ad.headline)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Asset(views.headline, Modifier.weight(1f, fill = false)) {
                        Text(
                            ad.headline.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SponsoredBadge()
                    ad.advertiser?.takeIf { it.isNotBlank() }?.let { advertiser ->
                        Asset(views.advertiser, Modifier.weight(0.6f, fill = false)) {
                            Text(
                                advertiser,
                                style = MaterialTheme.typography.bodySmall,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // Room for the AdChoices mark the SDK draws in the top-right corner, where
                    // a post has its ⋯ menu.
                    Spacer(Modifier.width(22.dp))
                }
                ad.body?.takeIf { it.isNotBlank() }?.let { body ->
                    Asset(views.body, Modifier.fillMaxWidth()) {
                        Text(
                            body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                ad.mediaContent?.let { media ->
                    // Same rule as post media: landscape keeps its shape, portrait is cut square.
                    val aspect = media.aspectRatio.takeIf { it > 0f }?.coerceIn(1f, 1.9f) ?: 1f
                    AndroidView(
                        modifier = Modifier.padding(top = 2.dp).fillMaxWidth().aspectRatio(aspect)
                            .clip(RoundedCornerShape(12.dp)),
                        factory = {
                            views.media.apply {
                                outlineProvider = object : ViewOutlineProvider() {
                                    override fun getOutline(view: View, outline: Outline) {
                                        outline.setRoundRect(0, 0, view.width, view.height, mediaRadius)
                                    }
                                }
                                clipToOutline = true
                            }
                        },
                        update = { it.mediaContent = media },
                    )
                }
                ad.callToAction?.takeIf { it.isNotBlank() }?.let { cta ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Asset(views.cta) {
                            Text(
                                cta,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                                modifier = Modifier
                                    .border(BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)), CircleShape)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider()
    }
}

/** Hosts one asset's ComposeView (the view AdMob registered) and draws [content] in it. */
@Composable
private fun Asset(view: ComposeView, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    AndroidView(
        modifier = modifier,
        factory = { view },
        update = { it.setContent { MaterialTheme(colorScheme = colors, typography = typography) { content() } } },
    )
}

@Composable
private fun SponsoredBadge() {
    Text(
        "Sponsored",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** The advertiser's icon in the avatar's place; their initial when the ad has none. */
@Composable
private fun AdIcon(drawable: Drawable?, headline: String?) {
    val bitmap = remember(drawable) { drawable?.toBitmap()?.asImageBitmap() }
    if (bitmap != null) {
        Image(
            bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(CircleShape),
        )
    } else {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                headline?.firstOrNull()?.uppercase().orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun Drawable.toBitmap(): Bitmap? {
    if (this is BitmapDrawable && bitmap != null) return bitmap
    val w = intrinsicWidth.takeIf { it > 0 } ?: return null
    val h = intrinsicHeight.takeIf { it > 0 } ?: return null
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, w, h)
    draw(canvas)
    return bmp
}
