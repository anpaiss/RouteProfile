package com.anpaiss.routeprofile

import android.content.Context
import android.widget.RemoteViews
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The "Route profile" field. The view is one bitmap of the cell ([ProfileRenderer]); the stream
 * publishes the distance still to go, so the field has a value if someone puts it as a number.
 * In the profile editor it draws the sample route; a tap is wired only outside the editor.
 */
class ProfileDataType(
    extension: String,
    private val state: StateFlow<ProfileState>,
    private val visible: StateFlow<Set<String>?>,
) : DataTypeImpl(extension, TYPE_ID) {

    companion object {
        const val TYPE_ID = "route-profile"
        /** The rider moves ~10 m/s at most on an e-MTB: a redraw every 2 s is plenty and cheap. */
        private const val REDRAW_MS = 2_000L

        /** Only what the field draws: no route draws "No route" whatever the grade or the speed do (Gemini 8.A.2). */
        fun ProfileState.forDrawing(): ProfileState =
            if (profile == null) ProfileState(paused = paused, smooth = smooth, graphOnly = graphOnly)
            else copy(fields = ClimbFields(), betterTop = if (zoom == Zoom.CLIMB) betterTop else null)

        /** A change the rider made or must see now (a tap, a pause, a new route, the settings): no 2 s wait. */
        fun urgent(a: ProfileState, b: ProfileState): Boolean =
            a.profile !== b.profile || a.zoom != b.zoom || a.paused != b.paused || a.smooth != b.smooth ||
                a.graphOnly != b.graphOnly || a.climb != b.climb || a.climbSpanM != b.climbSpanM ||
                a.locationOff != b.locationOff
    }

    override fun startStream(emitter: Emitter<StreamState>) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scope.launch {
            state.map { it.remainingM }.distinctUntilChanged().collect { v ->
                emitter.onNext(if (v == null) StreamState.NotAvailable
                    else StreamState.Streaming(DataPoint(dataTypeId, mapOf(DataType.Field.SINGLE to v))))
            }
        }
        emitter.setCancellable { scope.cancel() }
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val (w, h) = config.viewSize
        val density = context.resources.displayMetrics.density
        // While not recording (before the start or paused) a tap opens the climbs popup; otherwise it switches the zoom
        val tap = if (config.preview) null else TapReceiver.pendingIntent(context)
        val climbsPopup = if (config.preview) null else ClimbsActivity.pendingIntent(context)
        scope.launch {
            emitter.onNext(UpdateGraphicConfig(showHeader = false))
            val source = if (config.preview) flowOf(ProfileState.sample())
                // distinct BEFORE the visibility filter: back on the page the last state comes again and is drawn at
                // once, the Karoo may have lost the view meanwhile (Gemini 9.E.4)
                // with the units: a change of units draws again at once (the same state, so without the 2 s wait)
                else kotlinx.coroutines.flow.combine(state.map { it.forDrawing() }, Units.flow) { s, u -> s to u }
                    .distinctUntilChanged().map { it.first }
            // the panels' white by day (Panels, Background panel); a new style or the night redraws at once
            val look = kotlinx.coroutines.flow.combine(Prefs.styleFlow(context), com.anpaiss.karoopanels.PanelNight.of(context, config.preview)) { st, night ->
                ProfileRenderer.Ink(light = st.isPanel && !night) }
            var ink = ProfileRenderer.Ink(false)
            var last: ProfileState? = null
            var drawnAt = 0L
            // The position and the grade at most every 2 s; a tap, a pause or a new route at once (the old
            // delay() after each drawing held a tap up to 2 s, Gemini 8.A.2). A newer state cancels the wait.
            // visibility after the style and the night: a hidden field never draws (Antigravity, Stili 05)
            val both = kotlinx.coroutines.flow.combine(source, look) { s, k -> s to k }
            (if (config.preview) both else both.whileVisible(visible, dataTypeId)).collectLatest { (s, k) ->
                val inkChanged = k.light != ink.light
                val prev = last
                // the same state again = back on the page: at once, like an urgent change
                if (prev != null && s != prev && !urgent(prev, s) && !inkChanged) {
                    val wait = REDRAW_MS - (System.currentTimeMillis() - drawnAt)
                    if (wait > 0) delay(wait)
                }
                try {
                    val views = RemoteViews(context.packageName, R.layout.view_profile)
                    views.setImageViewBitmap(R.id.iv, ProfileRenderer.render(s, w, h, density, k))
                    (if (s.paused) climbsPopup else tap)?.let { views.setOnClickPendingIntent(R.id.root, it) }
                    emitter.updateView(views)
                } catch (_: Exception) { /* never take the field down with a drawing error */ }
                last = s
                ink = k   // after the drawing: a drawing cancelled halfway leaves the new ink still to draw at once
                drawnAt = System.currentTimeMillis()
            }
        }
        emitter.setCancellable { scope.cancel() }
    }
}
