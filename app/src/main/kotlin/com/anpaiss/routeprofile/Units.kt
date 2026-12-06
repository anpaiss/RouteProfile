package com.anpaiss.routeprofile

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Distances and heights in the rider's units, as set in the Karoo's profile (UserProfile.preferredUnit):
 * distance and elevation are two separate settings there. Set by the extension; everything stored stays metric.
 */
object Units {
    @Volatile var imperialDistance = false
    @Volatile var imperialElevation = false

    /** (distance, elevation) imperial, for the fields to draw again at once when the rider changes them (Gemini 14.A.1). */
    val flow = kotlinx.coroutines.flow.MutableStateFlow(false to false)

    fun set(distance: Boolean, elevation: Boolean) {
        imperialDistance = distance; imperialElevation = elevation
        flow.value = distance to elevation
    }

    private const val M_PER_MI = 1609.344
    private const val FT_PER_M = 3.28084

    /** A distance to a point: "350 m" / "1.2 km", or "800 ft" / "1.2 mi" (995 m and up in km, Gemini 8.A.5). */
    fun distance(m: Double): String = if (imperialDistance) {
        val ft = m * FT_PER_M
        if (ft < 995.0) "${(ft / 10.0).roundToInt() * 10} ft" else String.format(Locale.US, "%.1f mi", m / M_PER_MI)
    } else {
        if (m < 995.0) "${(m / 10.0).roundToInt() * 10} m" else String.format(Locale.US, "%.1f km", m / 1000.0)
    }

    /** One decimal, no unit: km or miles. */
    fun long(m: Double): Double = if (imperialDistance) m / M_PER_MI else m / 1000.0

    /** "km" or "mi". */
    val longUnit: String get() = if (imperialDistance) "mi" else "km"

    /** "4.2 km" / "2.6 mi". */
    fun long1(m: Double): String = String.format(Locale.US, "%.1f %s", long(m), longUnit)

    /** A round span of the settings: "10 km" / "6.2 mi" (the spans stay metric). */
    fun span(m: Double): String =
        if (imperialDistance) String.format(Locale.US, "%.1f mi", m / M_PER_MI)
        else if (m < 1000.0) "${m.roundToInt()} m" else "${(m / 1000.0).roundToInt()} km"

    /** A height, whole: metres or feet, without the unit. */
    fun height(m: Double): Long = Math.round(if (imperialElevation) m * FT_PER_M else m)

    /** "m" or "ft". */
    val heightUnit: String get() = if (imperialElevation) "ft" else "m"

    /** "245 m" / "804 ft". */
    fun heightText(m: Double): String = "${height(m)} $heightUnit"
}
