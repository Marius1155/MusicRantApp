# Fonts

The app uses exactly **three** fonts, all on Google Fonts (OFL):

| Role | Font | Where |
| --- | --- | --- |
| Body / default | **Inter** | everything not below |
| Titles / wordmark | **Black Han Sans** | headlines, titles, the `MusicRANT` wordmark |
| Accent (sparingly) | **Bebas Neue** | occasional fancy non-title text |

The structure is already wired: every text style routes through `ui/theme/Type.kt`
(`AppTypography` + `AppFonts`) and the wordmark is `ui/theme/Type.kt#Wordmark`. Until the
`.ttf` files are added, everything renders in system defaults.

## Add the files (one-time)

1. Download from Google Fonts and rename to lowercase-with-underscores:
   - Inter → `inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`, `inter_bold.ttf`
   - Black Han Sans → `black_han_sans_regular.ttf`
   - Bebas Neue → `bebas_neue_regular.ttf`
2. Drop them in:
   ```
   shared/src/commonMain/composeResources/font/
   ```
3. In `ui/theme/Type.kt`, replace the `FontFamily.Default` values in `AppFonts` with the
   resource-backed families:
   ```kotlin
   import androidx.compose.ui.text.font.Font
   import androidx.compose.ui.text.font.FontWeight
   import musicrantapp.shared.generated.resources.Res
   import musicrantapp.shared.generated.resources.*

   object AppFonts {
       val body = FontFamily(
           Font(Res.font.inter_regular, FontWeight.Normal),
           Font(Res.font.inter_medium, FontWeight.Medium),
           Font(Res.font.inter_semibold, FontWeight.SemiBold),
           Font(Res.font.inter_bold, FontWeight.Bold),
       )
       val title = FontFamily(Font(Res.font.black_han_sans_regular))
       val accent = FontFamily(Font(Res.font.bebas_neue_regular))
   }
   ```
   (`AppFonts` must become `@Composable`-friendly: make the families `val`s built with
   `org.jetbrains.compose.resources.Font` inside a `@Composable` accessor, or load them
   eagerly — the compose-resources `Font(...)` is a `@Composable`. Simplest is a
   `@Composable fun appFonts()` returning the three families and building `AppTypography`
   from it inside `AppTheme`.)

That's the only manual step; nothing else references font files directly.
