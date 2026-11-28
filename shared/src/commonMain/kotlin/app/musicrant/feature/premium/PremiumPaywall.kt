package app.musicrant.feature.premium

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.musicrant.core.platform.FullscreenDialog
import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.feature.detail.CardDivider
import app.musicrant.feature.detail.CardHeading
import app.musicrant.feature.detail.ColoredCard
import app.musicrant.feature.detail.DetailHeaderBand
import app.musicrant.feature.detail.GrayTail
import app.musicrant.feature.detail.MetaLine
import app.musicrant.feature.detail.Palette
import app.musicrant.feature.detail.SectionHeader
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.blackHanSans
import app.musicrant.ui.theme.textOn
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.absoluteValue
import kotlin.math.hypot

// The brand colors: the launch animation's gradient.
private val BrandTeal = Color(0xFF58ACC1)
private val BrandLilac = Color(0xFFDCA5EE)
private val BrandMint = Color(0xFF89D8B0)
// Lilac text on a light page needs more weight than the fill color has.
private val LilacInk = Color(0xFF9D5FB8)

private data class Perk(val icon: ImageVector, val title: String, val detail: String)

private data class Plan(
    val tier: String,
    val price: String,
    /** The plan's color: its band, its card, its button. */
    val color: Color,
    /** The gradient on its cover: the brand's three colors, weighted toward [color]. */
    val gradient: List<Color>,
    /** One full turn of the cover's gradient. DEAFENING spins at the launch animation's pace. */
    val spinMs: Int,
    val trialDays: Int?,
    val perks: List<Perk>,
)

private val PLANS = listOf(
    Plan(
        Tiers.BASIC, "$1.99",
        color = BrandTeal,
        gradient = listOf(BrandTeal, BrandMint, BrandTeal, BrandLilac, BrandTeal),
        spinMs = 5200,
        trialDays = null,
        perks = listOf(
            Perk(AppIcons.Edit, "Edit for an hour", "Fix a post up to 60 minutes after posting, not 5."),
            Perk(AppIcons.Comment, "Longer posts and reviews", "Posts up to 1,000 characters, reviews up to 10,000."),
            Perk(AppIcons.Movie, "Add to the catalog", "Music videos and live performances."),
            Perk(AppIcons.AddPhoto, "Suggest album covers", "Alternative artwork for any album."),
            Perk(AppIcons.Reply, "Replies shown higher", "A boost for your replies in threads."),
            Perk(AppIcons.Shield, "LOUD badge", "Next to your name."),
        ),
    ),
    Plan(
        Tiers.PRO, "$5.99",
        color = BrandLilac,
        gradient = listOf(BrandLilac, BrandTeal, BrandLilac, BrandMint, BrandLilac),
        spinMs = 1800,
        trialDays = 7,
        perks = listOf(
            Perk(AppIcons.Star, "Everything in LOUD", "Edit for an hour, add to the catalog, suggest covers."),
            Perk(AppIcons.Tune, "Category ratings", "Rate lyrics, production, vocals and more, one by one."),
            Perk(AppIcons.Palette, "Profile Studio", "Lay out your whole profile: pieces, colors, backgrounds, stickers."),
            Perk(AppIcons.Image, "Banner and colors", "A banner photo and your own profile colors."),
            Perk(AppIcons.Comment, "The longest posts and reviews", "Posts up to 2,000 characters, reviews up to 20,000."),
            Perk(AppIcons.Reply, "Replies shown highest", "The biggest boost in threads."),
            Perk(AppIcons.Shield, "DEAFENING badge", "Next to your name."),
        ),
    ),
)

/**
 * The premium page, laid out like a detail page: each plan has a "cover" (the launch animation's
 * spinning three-color gradient with the plan's name) floating over a band in the plan's color,
 * swiped through like an album's covers; then the price, the button, the plan's perks in its
 * colored card, and a plain comparison with the free plan on the gray below.
 *
 * The upgrade is still a mock that just flips the account's tier (no payment) so gated features
 * can be tested. [startTier] picks the plan it opens on.
 */
@Composable
fun PremiumPaywall(
    currentTier: String,
    onDismiss: () -> Unit,
    startTier: String = Tiers.BASIC,
) {
    val profileRepo: ProfileRepository = koinInject()
    val authRepo: AuthRepository = koinInject()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val startPage = PLANS.indexOfFirst { it.tier == startTier }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = startPage, pageCount = { PLANS.size })
    val plan = PLANS[pager.currentPage]
    val palette = planPalette(plan)

    FullscreenDialog(onDismissRequest = onDismiss) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                TopBar(onDismiss)

                DetailHeaderBand(palette, height = { it.square + 28.dp }) { sizes ->
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            // Covers either side shrink and fade a little as they slide away.
                            val away = (page - pager.currentPage - pager.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
                            PlanCover(
                                PLANS[page],
                                size = sizes.square,
                                modifier = Modifier.graphicsLayer {
                                    val s = 1f - 0.12f * away
                                    scaleX = s
                                    scaleY = s
                                    alpha = 1f - 0.4f * away
                                },
                            )
                        }
                    }
                }

                SegmentedPills(
                    options = PLANS.map { Tiers.label(it.tier) },
                    selectedIndex = pager.currentPage,
                    onSelect = { scope.launch { pager.animateScrollToPage(it) } },
                    accent = palette.box,
                    onAccent = palette.onBox,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 56.dp, vertical = 8.dp),
                )
                Text(
                    "${plan.price} a month",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
                MetaLine(listOfNotNull(plan.trialDays?.let { "$it days free" }, "Cancel anytime"))

                UpgradeButton(plan, currentTier, palette, busy) {
                    busy = true
                    scope.launch {
                        runCatching { profileRepo.setTier(plan.tier); authRepo.refreshUser() }
                        busy = false
                        onDismiss()
                    }
                }

                ColoredCard(palette) {
                    CardHeading("What you get", palette)
                    Spacer(Modifier.height(4.dp))
                    plan.perks.forEachIndexed { i, perk ->
                        if (i > 0) CardDivider(palette)
                        PerkRow(perk, palette)
                    }
                }

                GrayTail {
                    SectionHeader("Compare plans", onSeeAll = null)
                    CompareTable()
                    Text(
                        "Test build: upgrading switches your plan right away. No payment is taken.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 16.dp).navigationBarsPadding(),
                    )
                }
            }
        }
    }
}

/** The plan's colors as a detail page's palette, fading from one plan to the next. */
@Composable
private fun planPalette(plan: Plan): Palette {
    val dark = LocalIsDark.current
    val spec = tween<Color>(300)
    val box by animateColorAsState(plan.color, spec, label = "box")
    val onBox by animateColorAsState(textOn(plan.color), spec, label = "onBox")
    val accent by animateColorAsState(if (plan.color == BrandLilac && !dark) LilacInk else plan.color, spec, label = "accent")
    return Palette(box = box, onBox = onBox, star = onBox, accent = accent)
}

@Composable
private fun TopBar(onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { AppIcon(AppIcons.Close, size = 22.dp) }
        Text(
            "Premium",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/**
 * A plan's cover: the launch animation's blurred gradient turning behind the plan's name, set
 * like the launch wordmark (Black Han Sans, off-white, soft dark shadow). The artwork frame is
 * the detail pages' (10dp rounding, shadow, hairline).
 */
@Composable
private fun PlanCover(plan: Plan, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val angle by rememberInfiniteTransition(label = "cover")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(plan.spinMs, easing = LinearEasing)), label = "angle")
    Box(
        modifier.size(size).shadow(10.dp, shape).clip(shape).background(plan.color)
            .border(0.5.dp, Color.White.copy(alpha = 0.2f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().blur(size * 0.28f)) {
            val r = hypot(this.size.width, this.size.height) * 0.75f
            rotate(angle) {
                drawCircle(Brush.sweepGradient(plan.gradient, center), radius = r, center = center)
            }
        }
        val wordmark = TextStyle(
            fontFamily = blackHanSans(),
            color = Color(0xFFF4F2EE),
            shadow = Shadow(Color.Black.copy(alpha = 0.32f), Offset(0f, 5f), blurRadius = 16f),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("MusicRANT", style = wordmark.copy(fontSize = 15.sp))
            Text(
                Tiers.label(plan.tier),
                maxLines = 1,
                style = wordmark.copy(fontSize = if (plan.tier == Tiers.PRO) 36.sp else 58.sp),
            )
        }
    }
}

/** The song page's preview-button shape, in the plan's color. */
@Composable
private fun UpgradeButton(plan: Plan, currentTier: String, palette: Palette, busy: Boolean, onUpgrade: () -> Unit) {
    val name = Tiers.label(plan.tier)
    val isCurrent = currentTier == plan.tier
    val included = Tiers.rank(currentTier) > Tiers.rank(plan.tier)
    val active = !isCurrent && !included
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (active) palette.box else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .clickable(enabled = active && !busy, onClick = onUpgrade)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (active) palette.onBox else MaterialTheme.colorScheme.onSurfaceVariant
        when {
            busy -> CircularProgressIndicator(Modifier.size(20.dp), color = ink, strokeWidth = 2.dp)
            isCurrent -> Text("You're on $name", color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            included -> Text("Included in your plan", color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            else -> Text(
                plan.trialDays?.let { "Try $name free for $it days" } ?: "Get $name",
                color = ink,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PerkRow(perk: Perk, palette: Palette) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppIcon(perk.icon, tint = palette.onBox, size = 22.dp)
        Column(Modifier.weight(1f)) {
            Text(perk.title, color = palette.onBox, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(perk.detail, color = palette.onBoxDim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private data class CompareRow(val label: String, val free: String?, val loud: String?, val deafening: String?)

// null = not included.
private val COMPARE = listOf(
    CompareRow("Edit a post", "5 min", "1 hour", "1 hour"),
    CompareRow("Post length", "560", "1,000", "2,000"),
    CompareRow("Review length", "5,000", "10,000", "20,000"),
    CompareRow("Add videos and performances", null, "✓", "✓"),
    CompareRow("Suggest album covers", null, "✓", "✓"),
    CompareRow("Category ratings", null, null, "✓"),
    CompareRow("Profile Studio", null, null, "✓"),
    CompareRow("Banner and colors", null, null, "✓"),
    CompareRow("Reply boost", null, "✓", "✓✓"),
)

/** Free, LOUD and DEAFENING side by side: plain rows, the values in each plan's color. */
@Composable
private fun CompareTable() {
    val dark = LocalIsDark.current
    val loudInk = BrandTeal
    val deafInk = if (dark) BrandLilac else LilacInk
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Spacer(Modifier.weight(1.6f))
            listOf("Free" to muted, "LOUD" to loudInk, "DEAFENING" to deafInk).forEach { (name, ink) ->
                Text(
                    name,
                    color = ink,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        COMPARE.forEach { row ->
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(row.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.6f))
                listOf(row.free to muted, row.loud to loudInk, row.deafening to deafInk).forEach { (value, ink) ->
                    Text(
                        value ?: "–",
                        color = if (value == null) muted.copy(alpha = 0.5f) else ink,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
