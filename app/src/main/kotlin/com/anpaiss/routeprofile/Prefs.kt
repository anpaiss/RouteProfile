package com.anpaiss.routeprofile

import android.content.Context
import android.content.SharedPreferences
import com.anpaiss.karoopanels.PanelStyle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Settings of the app page. */
object Prefs {
    private const val FILE = "routeprofile"
    private const val AUTO_ZOOM = "auto_zoom"
    private const val AUTO_SPAN_M = "auto_span_m"
    private const val AUTO_NEAR_M = "auto_near_m"
    private const val SMOOTH = "smooth_colours"
    private const val GRAPH_ONLY = "graph_only"
    private const val LOCATION_CONSENT = "location_consent"
    private const val LOCATION_CONSENT_AT = "location_consent_at"

    private const val STYLE = "field_style"

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The fields' look, the same choice as in every extension of ours (Andrea 17/12/2026); Classic = the look before. */
    fun style(c: Context): PanelStyle = PanelStyle.of(sp(c).getString(STYLE, null))
    fun setStyle(c: Context, s: PanelStyle) { sp(c).edit().putString(STYLE, s.name).apply() }

    /** The style now and at every change, for the fields to redraw at once. */
    fun styleFlow(c: Context): Flow<PanelStyle> = callbackFlow {
        val prefs = sp(c)
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == STYLE) trySend(style(c)) }
        prefs.registerOnSharedPreferenceChangeListener(l)
        send(style(c))
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(l) }
    }

    fun autoZoom(c: Context): Boolean = sp(c).getBoolean(AUTO_ZOOM, true)

    fun setAutoZoom(c: Context, on: Boolean) { sp(c).edit().putBoolean(AUTO_ZOOM, on).apply() }

    /** What the auto zoom shows on a climb: 0 = the whole climb (default), else the next 10, 5 or 2 km (at most to the top). */
    fun autoSpanM(c: Context): Double = sp(c).getFloat(AUTO_SPAN_M, 0f).toDouble()

    fun setAutoSpanM(c: Context, m: Double) { sp(c).edit().putFloat(AUTO_SPAN_M, m.toFloat()).apply() }

    /** How far before a climb the auto zoom starts: 2 km, 1 km (default) or 500 m. */
    fun autoNearM(c: Context): Double = sp(c).getFloat(AUTO_NEAR_M, ZoomLogic.CLIMB_NEAR_M.toFloat()).toDouble()

    fun setAutoNearM(c: Context, m: Double) { sp(c).edit().putFloat(AUTO_NEAR_M, m.toFloat()).apply() }

    /** Smooth colours instead of bands (default off: bands). */
    fun smooth(c: Context): Boolean = sp(c).getBoolean(SMOOTH, false)

    fun setSmooth(c: Context, on: Boolean) { sp(c).edit().putBoolean(SMOOTH, on).apply() }

    /** Graph only, no top line (default off). */
    fun graphOnly(c: Context): Boolean = sp(c).getBoolean(GRAPH_ONLY, false)

    fun setGraphOnly(c: Context, on: Boolean) { sp(c).edit().putBoolean(GRAPH_ONLY, on).apply() }

    /** The rider's yes to using the Karoo's position (default no): asked before the position is used, revocable. */
    fun locationConsent(c: Context): Boolean = sp(c).getBoolean(LOCATION_CONSENT, false)

    /** When the rider said yes (ms), 0 = never or revoked. */
    fun locationConsentAt(c: Context): Long = sp(c).getLong(LOCATION_CONSENT_AT, 0L)

    fun setLocationConsent(c: Context, on: Boolean) {
        val e = sp(c).edit().putBoolean(LOCATION_CONSENT, on)
        if (on) e.putLong(LOCATION_CONSENT_AT, System.currentTimeMillis()) else e.remove(LOCATION_CONSENT_AT)
        e.apply()
    }

    /** Uncategorized climbs (an overpass, a short ramp) off by default, all the others on. */
    fun zoomOn(c: Context, cat: ClimbCategory): Boolean =
        sp(c).getBoolean("zoom_${cat.name}", cat != ClimbCategory.UNCATEGORIZED)

    fun setZoomOn(c: Context, cat: ClimbCategory, on: Boolean) { sp(c).edit().putBoolean("zoom_${cat.name}", on).apply() }

    fun zoomCategories(c: Context): Set<ClimbCategory> = ClimbCategory.entries.filter { zoomOn(c, it) }.toSet()
}
