package app.musicrant.feature.profile.design

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import app.musicrant.core.network.ApiException
import app.musicrant.core.platform.downscaleJpegAsync
import app.musicrant.data.media.ConfirmUploadRequest
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.media.UploadRequest
import app.musicrant.data.media.sniffContentType
import app.musicrant.data.profile.BannerStyle
import app.musicrant.data.profile.ButtonsStyle
import app.musicrant.data.profile.DesignDraftStore
import app.musicrant.data.profile.DesignElement
import app.musicrant.data.profile.DesignPresets
import app.musicrant.data.profile.ElementLayout
import app.musicrant.data.profile.Fill
import app.musicrant.data.profile.ProfileDesign
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.profile.PublicProfile
import app.musicrant.data.profile.StatsStyle
import app.musicrant.data.profile.Sticker
import app.musicrant.data.profile.TabsStyle
import app.musicrant.data.profile.sanitized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// The largest design image worth uploading (backgrounds fill a phone at 3x).
private const val DESIGN_IMAGE_MAX = 2048
private const val HISTORY = 80
const val STICKER_PREFIX = "sticker:"

/** "sticker:<id>" → id, or null for a regular piece. */
fun String.stickerId(): Long? = if (startsWith(STICKER_PREFIX)) removePrefix(STICKER_PREFIX).toLongOrNull() else null

data class StudioState(
    val profile: PublicProfile? = null,
    val design: ProfileDesign = ProfileDesign(),
    /** The design as last loaded or saved, to tell whether there's anything to save. */
    val saved: ProfileDesign = ProfileDesign(),
    /** The account already has a design (so saving an untouched draft still means something). */
    val hasDesign: Boolean = false,
    /** A DesignElement id, or "sticker:<id>". */
    val selected: String? = null,
    /** A piece is being dragged, pinched or twisted on the preview. */
    val transforming: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val uploading: Boolean = false,
    val error: String? = null,
    /** A short confirmation shown over the preview (cleared after a moment). */
    val toast: String? = null,
    val done: Boolean = false,
    /** Bumped to replay the entrance animation in the preview. */
    val replay: Int = 0,
) {
    val dirty: Boolean get() = design != saved
    val canSave: Boolean get() = (dirty || !hasDesign) && !saving && !loading && profile != null
}

/**
 * Profile Studio: a draft [ProfileDesign] with undo/redo, driven by the controls and by
 * dragging, pinching and twisting pieces on the live preview. Saving stores it on the account.
 *
 * Two kinds of change: [update] is one discrete step (a toggle, a chip, a preset) and is always
 * its own undo entry. [edit] + [commit] bracket a continuous one (a slider drag, a gesture on the
 * preview): however many values pass through, undo returns to where the drag started.
 */
@OptIn(ExperimentalTime::class)
class ProfileStudioViewModel(
    private val repo: ProfileRepository,
    private val uploader: S3Uploader,
    private val drafts: DesignDraftStore,
    private val userId: Long,
) : ViewModel() {

    private val _ui = MutableStateFlow(StudioState())
    val ui: StateFlow<StudioState> = _ui.asStateFlow()

    private val undo = ArrayDeque<ProfileDesign>()
    private val redo = ArrayDeque<ProfileDesign>()

    /** The design before the continuous edit in progress, if any. */
    private var editStart: ProfileDesign? = null

    init {
        viewModelScope.launch {
            try {
                val p = repo.profile(userId)
                // Pulls anything stranded outside the header back in (see sanitized()).
                val d = (p.design ?: startingDesign(p)).sanitized()
                // An unsaved draft from last time (left by accident) comes back on top.
                val draft = drafts.load(userId)?.sanitized()?.takeIf { it != d }
                _ui.update {
                    it.copy(
                        profile = p, design = draft ?: d, saved = d, hasDesign = p.design != null, loading = false,
                        toast = if (draft != null) "Restored your unsaved draft" else null,
                    )
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = (e as? ApiException)?.message ?: "Couldn't load your profile.") }
            }
        }
    }

    /** A first design from their own colors, so it already feels like theirs. */
    private fun startingDesign(p: PublicProfile): ProfileDesign {
        val c = p.colors ?: return ProfileDesign()
        return ProfileDesign(
            banner = BannerStyle(fill = Fill(type = "solid", colors = listOf(c.primaryLight)), fadeBottom = 0f),
            stats = StatsStyle(fill = Fill(type = "solid", colors = listOf(c.primaryLight)), ink = c.primaryLightText),
            buttons = ButtonsStyle(fill = Fill(type = "solid", colors = listOf(c.secondaryLight)), ink = c.secondaryLightText),
            tabs = TabsStyle(fill = Fill(type = "solid", colors = listOf(c.primaryLight)), ink = c.primaryLightText),
            accent = c.secondaryLight,
        )
    }

    // MARK: history

    private fun apply(after: ProfileDesign) {
        _ui.update { it.copy(design = after, canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty()) }
        // Discrete changes are stored at once; continuous ones when they commit.
        if (editStart == null) persistDraft()
    }

    private fun persistDraft() {
        val s = _ui.value
        if (s.design != s.saved) drafts.save(userId, s.design) else drafts.clear(userId)
    }

    private fun record(d: ProfileDesign) {
        undo.addLast(d)
        while (undo.size > HISTORY) undo.removeFirst()
        redo.clear()
    }

    /** One discrete change: always its own undo step. */
    fun update(change: (ProfileDesign) -> ProfileDesign) {
        commit()
        val before = _ui.value.design
        val after = change(before).sanitized()
        if (after == before) return
        record(before)
        apply(after)
    }

    /** Part of a continuous change (a slider mid-drag). Finish with [commit]. */
    fun edit(change: (ProfileDesign) -> ProfileDesign) {
        val before = _ui.value.design
        val after = change(before).sanitized()
        if (after == before) return
        if (editStart == null) editStart = before
        apply(after)
    }

    /** Ends a continuous change: one undo step back to where it started. */
    fun commit() {
        val start = editStart ?: return
        editStart = null
        if (start != _ui.value.design) record(start)
        _ui.update { it.copy(canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty()) }
        persistDraft()
    }

    fun undo() {
        commit()
        val prev = undo.removeLastOrNull() ?: return
        redo.addLast(_ui.value.design)
        apply(prev)
    }

    fun redo() {
        commit()
        val next = redo.removeLastOrNull() ?: return
        undo.addLast(_ui.value.design)
        apply(next)
    }

    // MARK: selection + preview gestures

    fun select(id: String?) {
        commit()
        _ui.update { it.copy(selected = id) }
    }

    fun replayEntrance() = _ui.update { it.copy(replay = it.replay + 1) }

    fun transform(id: String, dx: Float, dy: Float, zoom: Float, turn: Float) {
        if (!_ui.value.transforming) _ui.update { it.copy(transforming = true) }
        edit { d ->
            val sid = id.stickerId()
            if (sid != null) {
                d.copy(stickers = d.stickers.map { s ->
                    if (s.id != sid) s else s.copy(
                        // The centre stays inside the header, where it can still be touched.
                        x = snapX((s.x + dx).coerceIn(0f, 1f)),
                        y = (s.y + dy).coerceIn(0f, d.canvasHeight),
                        size = (s.size * zoom).coerceIn(12f, 400f),
                        rotation = normalizeDeg(s.rotation + turn),
                    )
                })
            } else {
                val l = d.layout[id] ?: ElementLayout()
                d.copy(layout = d.layout + (id to l.copy(
                    x = snapX((l.x + dx).coerceIn(0f, 1f)),
                    y = (l.y + dy).coerceIn(0f, d.canvasHeight),
                    scale = (l.scale * zoom).coerceIn(0.2f, 4f),
                    rotation = normalizeDeg(l.rotation + turn),
                )))
            }
        }
    }

    /** Pieces snap to the centre line when they're dragged close to it. */
    private fun snapX(x: Float) = if (kotlin.math.abs(x - 0.5f) < 0.015f) 0.5f else x

    private fun normalizeDeg(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        // Snap to straight when within a couple of degrees.
        return if (kotlin.math.abs(d) < 1.5f) 0f else d
    }

    fun transformEnd() {
        _ui.update { it.copy(transforming = false) }
        commit()
    }

    // MARK: pieces

    fun updateLayout(id: String, change: (ElementLayout) -> ElementLayout) = update { d ->
        d.copy(layout = d.layout + (id to change(d.layout[id] ?: ElementLayout())))
    }

    fun editLayout(id: String, change: (ElementLayout) -> ElementLayout) = edit { d ->
        d.copy(layout = d.layout + (id to change(d.layout[id] ?: ElementLayout())))
    }

    /** Moves the selected piece or sticker by a few dp (the nudge arrows). */
    fun nudge(id: String, dx: Float, dy: Float, widthDp: Float) {
        val fx = if (widthDp > 0f) dx / widthDp else 0f
        val sid = id.stickerId()
        update { d ->
            if (sid != null) d.copy(stickers = d.stickers.map { s ->
                if (s.id != sid) s else s.copy(x = (s.x + fx).coerceIn(0f, 1f), y = (s.y + dy).coerceIn(0f, d.canvasHeight))
            })
            else {
                val l = d.layout[id] ?: ElementLayout()
                d.copy(layout = d.layout + (id to l.copy(x = (l.x + fx).coerceIn(0f, 1f), y = (l.y + dy).coerceIn(0f, d.canvasHeight))))
            }
        }
    }

    fun centerHorizontally(id: String) {
        val sid = id.stickerId()
        update { d ->
            if (sid != null) d.copy(stickers = d.stickers.map { if (it.id == sid) it.copy(x = 0.5f) else it })
            else d.copy(layout = d.layout + (id to (d.layout[id] ?: ElementLayout()).copy(x = 0.5f)))
        }
    }

    fun straighten(id: String) {
        val sid = id.stickerId()
        update { d ->
            if (sid != null) d.copy(stickers = d.stickers.map { if (it.id == sid) it.copy(rotation = 0f) else it })
            else d.copy(layout = d.layout + (id to (d.layout[id] ?: ElementLayout()).copy(rotation = 0f)))
        }
    }

    fun toggleVisible(id: String) {
        if (id.stickerId() != null) return
        updateLayout(id) { it.copy(visible = !it.visible) }
    }

    /** Puts one piece back where the classic layout has it (size and turn included). */
    fun resetPlacement(id: String) {
        if (id.stickerId() != null) return
        updateLayout(id) { DesignPresets.classicLayout[id] ?: it }
    }

    // MARK: layering (one z order across pieces and stickers)

    /** Every piece and sticker, bottom to top. */
    fun layerOrder(d: ProfileDesign = _ui.value.design): List<String> {
        val pieces = d.layout.map { (id, l) -> id to l.z }
        val stickers = d.stickers.map { STICKER_PREFIX + it.id to it.z }
        // Stickers above pieces at the same z (that's how they're drawn).
        return (pieces.map { Triple(it.first, it.second, 0) } + stickers.map { Triple(it.first, it.second, 1) })
            .sortedWith(compareBy({ it.second }, { it.third }))
            .map { it.first }
    }

    private fun withZ(d: ProfileDesign, order: List<String>): ProfileDesign {
        val z = order.withIndex().associate { (i, id) -> id to i }
        return d.copy(
            layout = d.layout.mapValues { (id, l) -> l.copy(z = z[id] ?: l.z) },
            stickers = d.stickers.map { s -> s.copy(z = z[STICKER_PREFIX + s.id] ?: s.z) },
        )
    }

    /** Moves [id] one step up (+1) or down (-1) in the stack, or all the way (toEnd). */
    fun reorder(id: String, step: Int, toEnd: Boolean = false) = update { d ->
        val order = layerOrder(d).toMutableList()
        val i = order.indexOf(id)
        if (i < 0) return@update d
        order.removeAt(i)
        val target = if (toEnd) (if (step > 0) order.size else 0) else (i + step).coerceIn(0, order.size)
        order.add(target, id)
        withZ(d, order)
    }

    // MARK: stickers

    fun addSticker(kind: String, text: String = "") {
        val id = Clock.System.now().toEpochMilliseconds()
        val d = _ui.value.design
        val accent = d.accent ?: "#FFD166"
        update {
            val top = (it.layout.values.maxOfOrNull { l -> l.z } ?: 0).coerceAtLeast(it.stickers.maxOfOrNull { s -> s.z } ?: 0) + 1
            it.copy(stickers = it.stickers + Sticker(
                id = id, kind = kind, text = text,
                fill = Fill(type = "solid", colors = listOf(accent)),
                // Somewhere in the top half, not on top of the last one.
                x = 0.2f + (it.stickers.size % 5) * 0.15f,
                y = 50f + (it.stickers.size % 4) * 36f,
                z = top,
            ))
        }
        select(STICKER_PREFIX + id)
    }

    fun duplicateSticker(id: Long) {
        val s = _ui.value.design.stickers.firstOrNull { it.id == id } ?: return
        val newId = Clock.System.now().toEpochMilliseconds()
        update { d ->
            d.copy(stickers = d.stickers + s.copy(id = newId, x = (s.x + 0.08f).coerceIn(0f, 1f), y = s.y + 24f, z = s.z + 1))
        }
        select(STICKER_PREFIX + newId)
    }

    fun updateSticker(id: Long, change: (Sticker) -> Sticker) = update { d ->
        d.copy(stickers = d.stickers.map { if (it.id == id) change(it) else it })
    }

    fun editSticker(id: Long, change: (Sticker) -> Sticker) = edit { d ->
        d.copy(stickers = d.stickers.map { if (it.id == id) change(it) else it })
    }

    fun removeSticker(id: Long) {
        update { d -> d.copy(stickers = d.stickers.filterNot { it.id == id }) }
        select(null)
    }

    /** Delete (a sticker) or hide (a piece): what the trash button on the selection does. */
    fun removeSelected() {
        val id = _ui.value.selected ?: return
        val sid = id.stickerId()
        if (sid != null) removeSticker(sid) else { updateLayout(id) { it.copy(visible = false) }; select(null) }
    }

    // MARK: looks

    fun applyPreset(preset: ProfileDesign) {
        // Their own stickers stay; the previous look's decorations go, this look's come in.
        update { current -> preset.copy(stickers = current.stickers.filterNot(DesignPresets::isPresetSticker) + preset.stickers) }
        replayEntrance()
    }

    fun startFromMyColors() {
        val p = _ui.value.profile ?: return
        update { startingDesign(p).copy(stickers = it.stickers.filterNot(DesignPresets::isPresetSticker)) }
        replayEntrance()
    }

    fun resetLayout() = update { it.copy(layout = DesignPresets.classicLayout) }

    fun clearStickers() = update { it.copy(stickers = emptyList()) }

    /** Upload a picked (and cropped) image; [onUrl] receives its CDN address for the design. */
    fun uploadImage(bytes: ByteArray, onUrl: (String) -> Unit) {
        if (_ui.value.uploading) return
        _ui.update { it.copy(uploading = true, error = null) }
        viewModelScope.launch {
            try {
                val small = downscaleJpegAsync(bytes, DESIGN_IMAGE_MAX)
                val ticket = repo.designImageUploadUrl(UploadRequest(sniffContentType(small), small.size))
                uploader.upload(ticket, small)
                val url = repo.confirmDesignImage(ConfirmUploadRequest(ticket.mediaToken))
                _ui.update { it.copy(uploading = false) }
                onUrl(url)
            } catch (e: ApiException) {
                _ui.update { it.copy(uploading = false, error = e.message.ifBlank { "That image couldn't be used." }) }
            } catch (e: Throwable) {
                _ui.update { it.copy(uploading = false, error = "Couldn't upload that image.") }
            }
        }
    }

    fun save(andClose: Boolean = true) {
        if (_ui.value.saving) return
        commit()
        _ui.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val d = _ui.value.design
                repo.saveDesign(d)
                SessionEvents.emit(SessionEvent.ProfileChanged(userId))
                drafts.clear(userId)
                _ui.update { it.copy(saving = false, saved = d, hasDesign = true, done = andClose, toast = if (andClose) null else "Saved") }
            } catch (e: ApiException) {
                _ui.update { it.copy(saving = false, error = e.message.ifBlank { "Couldn't save your design." }) }
            } catch (e: Throwable) {
                _ui.update { it.copy(saving = false, error = "Couldn't save your design. Check your connection.") }
            }
        }
    }

    /** Back to the standard profile (the design is deleted). */
    fun removeDesign() {
        viewModelScope.launch {
            runCatching { repo.resetDesign() }
                .onSuccess {
                    drafts.clear(userId)
                    SessionEvents.emit(SessionEvent.ProfileChanged(userId))
                    _ui.update { it.copy(saved = it.design, done = true) }
                }
                .onFailure { _ui.update { it.copy(error = "Couldn't remove your design.") } }
        }
    }

    /** Leaving on purpose without saving: the draft goes too. */
    fun discardDraft() = drafts.clear(userId)

    fun clearError() = _ui.update { it.copy(error = null) }
    fun clearToast() = _ui.update { it.copy(toast = null) }

    /** The pieces a selection can be, in display order (for the layers list and the picker). */
    fun labelFor(id: String): String = if (id.stickerId() != null) {
        val s = _ui.value.design.stickers.firstOrNull { it.id == id.stickerId() }
        when (s?.kind) { null -> "Sticker"; "emoji" -> s.text.ifBlank { "Emoji" }; "text" -> "“${s.text}”"; else -> s.kind.replaceFirstChar { it.uppercase() } }
    } else DesignElement.of(id)?.label ?: id
}
