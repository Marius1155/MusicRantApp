package app.musicrant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import musicrantapp.shared.generated.resources.Res
import musicrantapp.shared.generated.resources.black_han_sans_regular
import org.jetbrains.compose.resources.Font

/**
 * The app's three fonts (only these three are allowed):
 *   - [body]   = Inter            — default / body text
 *   - [title]  = Black Han Sans   — titles and the "MusicRANT" wordmark
 *   - [accent] = Bebas Neue       — fancier non-title text, used sparingly
 *
 * Black Han Sans IS bundled (composeResources/font/black_han_sans_regular.ttf) and used via
 * [blackHanSans] by the wordmark and the launch animation; titles elsewhere still use [title].
 *
 * TODO(fonts): the other .ttf files aren't in the repo. Download from Google Fonts and drop into
 * `shared/src/commonMain/composeResources/font/` (see FONTS.md), then replace the
 * FontFamily.Default values below with the resource-backed families. Until then everything
 * renders in system defaults, but the structure (every style routed through these three) is
 * already in place, so nothing else needs to change when you add the files.
 */
object AppFonts {
    val body: FontFamily = FontFamily.Default     // Inter
    val title: FontFamily = FontFamily.Default    // Black Han Sans
    val accent: FontFamily = FontFamily.Default   // Bebas Neue
}

/**
 * Black Han Sans, loaded from the bundled font (composeResources/font). Compose-resources fonts
 * are composable, hence a function rather than a value in [AppFonts]. It has a single weight,
 * already very heavy: use it at FontWeight.Normal, or the system fakes an even bolder one.
 */
@Composable
fun blackHanSans(): FontFamily = FontFamily(Font(Res.font.black_han_sans_regular))

private val Base = Typography()

/** Material typography with our families: titles/headlines in [AppFonts.title], the rest in body. */
val AppTypography: Typography = Base.copy(
    displayLarge = Base.displayLarge.copy(fontFamily = AppFonts.title),
    displayMedium = Base.displayMedium.copy(fontFamily = AppFonts.title),
    displaySmall = Base.displaySmall.copy(fontFamily = AppFonts.title),
    headlineLarge = Base.headlineLarge.copy(fontFamily = AppFonts.title),
    headlineMedium = Base.headlineMedium.copy(fontFamily = AppFonts.title),
    headlineSmall = Base.headlineSmall.copy(fontFamily = AppFonts.title),
    titleLarge = Base.titleLarge.copy(fontFamily = AppFonts.title),
    titleMedium = Base.titleMedium.copy(fontFamily = AppFonts.body),
    titleSmall = Base.titleSmall.copy(fontFamily = AppFonts.body),
    bodyLarge = Base.bodyLarge.copy(fontFamily = AppFonts.body),
    bodyMedium = Base.bodyMedium.copy(fontFamily = AppFonts.body),
    bodySmall = Base.bodySmall.copy(fontFamily = AppFonts.body),
    labelLarge = Base.labelLarge.copy(fontFamily = AppFonts.body),
    labelMedium = Base.labelMedium.copy(fontFamily = AppFonts.body),
    labelSmall = Base.labelSmall.copy(fontFamily = AppFonts.body),
)

/** The "MusicRANT" wordmark — always Black Han Sans (capitalized exactly this way). */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Text(
        text = "MusicRANT",
        modifier = modifier,
        fontFamily = blackHanSans(),
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        color = MaterialTheme.colorScheme.primary,
    )
}
