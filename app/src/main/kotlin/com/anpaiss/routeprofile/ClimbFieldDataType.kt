package com.anpaiss.routeprofile

import android.content.Context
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * One climb number as a single field, drawn like the Karoo's own fields ([NativeField]).
 * The stream publishes the raw value (metres or %), -1 when there is none, so BigFields can
 * show it in large digits.
 */
class ClimbFieldDataType(
    extension: String,
    typeId: String,
    private val title: String,
    private val state: StateFlow<ProfileState>,
    private val visible: StateFlow<Set<String>?>,
    private val value: (ClimbFields) -> Double?,
    private val format: (Double) -> String,
) : DataTypeImpl(extension, typeId) {

    companion object {
        fun all(extension: String, state: StateFlow<ProfileState>, visible: StateFlow<Set<String>?>) = listOf(
            ClimbFieldDataType(extension, "to-climb", "TO CLIMB", state, visible, { it.toStartM }, ::distance),
            ClimbFieldDataType(extension, "to-top", "TO TOP", state, visible, { it.toTopM }, ::distance),
            ClimbFieldDataType(extension, "up-to-top", "UP TO TOP", state, visible, { it.upToTopM }, Units::heightText),
            ClimbFieldDataType(extension, "grade-to-top", "GRADE TO TOP", state, visible, { it.gradeToTopPct }, { "${it.roundToInt()} %" }),
        )

        /** In the rider's units ([Units.distance]). */
        fun distance(m: Double): String = Units.distance(m)

        private val SAMPLE = ClimbFields(toStartM = 1_200.0, toTopM = 3_700.0, upToTopM = 245.0, gradeToTopPct = 8.0)
    }

    /** The panels' look (Andrea 17/12/2026, "stili COERENTI"): the number big, no colour (the climb's numbers need none). */
    private fun panel(context: Context, config: ViewConfig, text: String, night: Boolean): android.widget.RemoteViews {
        val (w, h) = config.viewSize
        val m = com.anpaiss.karoopanels.PanelModel(w = w, h = h,
            wants = com.anpaiss.karoopanels.PanelLayout.Wants(side = false, bar = false, graph = false),
            title = title, text = text, template = if (dataTypeId.endsWith("grade-to-top")) "00 %" else if (dataTypeId.endsWith("up-to-top")) "0000 m" else "00.0 km",
            align = com.anpaiss.karoopanels.Align.CENTER, font = com.anpaiss.karoopanels.NumberFont.CONDENSED, digitH = 0f,
            textZone = null, missing = text.none { it.isDigit() }, side = emptyList(), bar = null, graph = null, edge = null,
            split = null, night = night)
        return com.anpaiss.karoopanels.PanelView.field(context, m.copy(digitH = com.anpaiss.karoopanels.PanelView.digitHeight(context, m)), band = false)
    }

    override fun startStream(emitter: Emitter<StreamState>) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scope.launch {
            state.map { value(it.fields)?.takeIf { v -> v.isFinite() } ?: -1.0 }.distinctUntilChanged().collect { v ->
                emitter.onNext(StreamState.Streaming(DataPoint(dataTypeId, mapOf(DataType.Field.SINGLE to v))))
            }
        }
        emitter.setCancellable { scope.cancel() }
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scope.launch {
            emitter.onNext(UpdateGraphicConfig(showHeader = false))
            // with the units: a change of units draws again at once (Gemini 14.A.1)
            val source = if (config.preview) flowOf(SAMPLE) else kotlinx.coroutines.flow.combine(state.map { it.fields }, Units.flow) { f, _ -> f }
            // NaN never reaches roundToInt(); the light/dark mode is part of the drawing (Gemini 8.A.4, 8.A.5)
            val texts = kotlinx.coroutines.flow.combine(source.map { f -> value(f)?.takeIf { it.isFinite() }?.let(format) ?: "--" },
                Prefs.styleFlow(context), com.anpaiss.karoopanels.PanelNight.of(context, config.preview)) { text, style, night ->
                Triple(text, style, night)   // the night is part of the drawing (Gemini 8.A.5)
            }.distinctUntilChanged()
            val shown = if (config.preview) texts else texts.whileVisible(visible, dataTypeId)
            shown.collect { (text, style, night) ->
                try {
                    emitter.updateView(if (style.isPanel) panel(context, config, text, night) else NativeField.views(context, config, title, text))
                } catch (_: Exception) { }
            }
        }
        emitter.setCancellable { scope.cancel() }
    }
}
