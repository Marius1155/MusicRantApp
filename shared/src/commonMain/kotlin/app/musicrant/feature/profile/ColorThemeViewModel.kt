package app.musicrant.feature.profile

import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.profile.CustomColorsRequest
import app.musicrant.data.profile.MyAccount
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.ui.theme.hexToColorOrNull
import app.musicrant.ui.theme.starOn
import app.musicrant.ui.theme.textOn
import app.musicrant.ui.theme.toHex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SlotKey { PRIMARY_LIGHT, PRIMARY_DARK, SECONDARY_LIGHT, SECONDARY_DARK }

/** One background and its optional text/star overrides; null override = use the suggestion. */
data class ColorSlot(
    val bg: Color,
    val textOverride: Color? = null,
    val starOverride: Color? = null,
) {
    val text: Color get() = textOverride ?: textOn(bg)
    val star: Color get() = starOverride ?: starOn(bg)
}

data class ColorThemeUiState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null,
    val slots: Map<SlotKey, ColorSlot> = emptyMap(),
    val pictureSwatches: List<Color> = emptyList(),
)

// Backend defaults when there's no picture palette yet (mirror app/utils/colors._base_backgrounds).
private const val DEF_PRIMARY_LIGHT = "#2c3e50"
private const val DEF_SECONDARY_LIGHT = "#7f8c8d"
private const val DEF_PRIMARY_DARK = "#5dade2"
private const val DEF_SECONDARY_DARK = "#aab7b8"

/** Edits the DEAFENING custom palette (PUT /users/me/colors). */
class ColorThemeViewModel(private val repo: ProfileRepository) : ViewModel() {

    private val _ui = MutableStateFlow(ColorThemeUiState())
    val ui: StateFlow<ColorThemeUiState> = _ui.asStateFlow()

    private var pictureBgs: Map<SlotKey, Color> = emptyMap()

    init {
        load()
    }

    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val acc = repo.me()
                pictureBgs = pictureBackgrounds(acc)
                val slots = if (acc.hasCustomPalette) customSlots(acc) else pictureBgs.mapValues { ColorSlot(it.value) }
                _ui.update {
                    it.copy(
                        loading = false,
                        slots = slots,
                        pictureSwatches = pictureBgs.values.distinctBy { c -> c.toHex() },
                    )
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = "Couldn't load your colors.") }
            }
        }
    }

    fun setBackground(key: SlotKey, color: Color) = updateSlot(key) { it.copy(bg = color) }
    fun setTextOverride(key: SlotKey, color: Color?) = updateSlot(key) { it.copy(textOverride = color) }
    fun setStarOverride(key: SlotKey, color: Color?) = updateSlot(key) { it.copy(starOverride = color) }

    /** Reset every slot to the profile-picture palette (live; persists on Save). */
    fun resetToPicture() {
        if (pictureBgs.isEmpty()) return
        _ui.update { it.copy(slots = pictureBgs.mapValues { e -> ColorSlot(e.value) }) }
    }

    fun save(onDone: () -> Unit) {
        val slots = _ui.value.slots
        if (_ui.value.saving || slots.size < 4) return
        _ui.update { it.copy(saving = true, error = null) }
        val pl = slots.getValue(SlotKey.PRIMARY_LIGHT)
        val pd = slots.getValue(SlotKey.PRIMARY_DARK)
        val sl = slots.getValue(SlotKey.SECONDARY_LIGHT)
        val sd = slots.getValue(SlotKey.SECONDARY_DARK)
        val req = CustomColorsRequest(
            primaryLight = pl.bg.toHex(), primaryDark = pd.bg.toHex(),
            secondaryLight = sl.bg.toHex(), secondaryDark = sd.bg.toHex(),
            primaryLightText = pl.textOverride?.toHex(), primaryLightStar = pl.starOverride?.toHex(),
            primaryDarkText = pd.textOverride?.toHex(), primaryDarkStar = pd.starOverride?.toHex(),
            secondaryLightText = sl.textOverride?.toHex(), secondaryLightStar = sl.starOverride?.toHex(),
            secondaryDarkText = sd.textOverride?.toHex(), secondaryDarkStar = sd.starOverride?.toHex(),
        )
        viewModelScope.launch {
            try {
                val me = repo.setColors(req)
                _ui.update { it.copy(saving = false) }
                SessionEvents.emit(SessionEvent.ProfileChanged(me.id))
                onDone()
            } catch (e: ApiException) {
                _ui.update { it.copy(saving = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(saving = false, error = "Couldn't save your colors.") }
            }
        }
    }

    private fun updateSlot(key: SlotKey, transform: (ColorSlot) -> ColorSlot) {
        _ui.update { state ->
            val current = state.slots[key] ?: return@update state
            state.copy(slots = state.slots + (key to transform(current)))
        }
    }

    private fun pictureBackgrounds(acc: MyAccount): Map<SlotKey, Color> = mapOf(
        SlotKey.PRIMARY_LIGHT to (hexToColorOrNull(acc.picPrimaryLight) ?: hexToColorOrNull(DEF_PRIMARY_LIGHT)!!),
        SlotKey.PRIMARY_DARK to (hexToColorOrNull(acc.picPrimaryDark) ?: hexToColorOrNull(DEF_PRIMARY_DARK)!!),
        SlotKey.SECONDARY_LIGHT to (hexToColorOrNull(acc.picSecondaryLight) ?: hexToColorOrNull(DEF_SECONDARY_LIGHT)!!),
        SlotKey.SECONDARY_DARK to (hexToColorOrNull(acc.picSecondaryDark) ?: hexToColorOrNull(DEF_SECONDARY_DARK)!!),
    )

    private fun customSlots(acc: MyAccount): Map<SlotKey, ColorSlot> = mapOf(
        SlotKey.PRIMARY_LIGHT to slot(acc.customPrimaryLight, acc.customPrimaryLightText, acc.customPrimaryLightStar, SlotKey.PRIMARY_LIGHT),
        SlotKey.PRIMARY_DARK to slot(acc.customPrimaryDark, acc.customPrimaryDarkText, acc.customPrimaryDarkStar, SlotKey.PRIMARY_DARK),
        SlotKey.SECONDARY_LIGHT to slot(acc.customSecondaryLight, acc.customSecondaryLightText, acc.customSecondaryLightStar, SlotKey.SECONDARY_LIGHT),
        SlotKey.SECONDARY_DARK to slot(acc.customSecondaryDark, acc.customSecondaryDarkText, acc.customSecondaryDarkStar, SlotKey.SECONDARY_DARK),
    )

    /** Build a slot, treating a saved companion equal to the auto-suggestion as "not overridden". */
    private fun slot(bgHex: String, textHex: String, starHex: String, key: SlotKey): ColorSlot {
        val bg = hexToColorOrNull(bgHex) ?: pictureBgs[key] ?: hexToColorOrNull(DEF_PRIMARY_LIGHT)!!
        val text = hexToColorOrNull(textHex)
        val star = hexToColorOrNull(starHex)
        return ColorSlot(
            bg = bg,
            textOverride = text?.takeIf { it.toHex() != textOn(bg).toHex() },
            starOverride = star?.takeIf { it.toHex() != starOn(bg).toHex() },
        )
    }
}
