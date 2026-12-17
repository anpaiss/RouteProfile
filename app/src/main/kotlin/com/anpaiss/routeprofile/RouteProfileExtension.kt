package com.anpaiss.routeprofile

import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.KarooExtension
import io.hammerhead.karooext.models.ActiveRidePage
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.OnLocationChanged
import io.hammerhead.karooext.models.OnNavigationState
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.RideState
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Reads the route the Karoo is navigating (its elevation polyline already carries the distance
 * along the route), where the rider is on it, and the climbs; keeps one [ProfileState] for the field.
 *
 * Position: routeDistance - DISTANCE_TO_DESTINATION when the Karoo publishes it (as boschRange),
 * otherwise the GPS fix projected onto the route line. Only with the rider's yes in the app ([Prefs.locationConsent]):
 * without it no position is read or kept, and the profile draws without the rider on it.
 */
class RouteProfileExtension : KarooExtension("routeprofile", BuildConfig.VERSION_NAME) {

    companion object {
        @Volatile var instance: RouteProfileExtension? = null
            private set

        /** BetterETA's "Time to Top" stream: seconds, and the metres to the top under [TOP_M_FIELD]. */
        val BETTER_ETA_TOP = DataType.dataTypeId("better-eta", "eta-time-to-top")
        const val TOP_M_FIELD = "top_m"
        /** Above this (about 4 km/h) the rider is moving. */
        const val MOVING_MS = 1.1
    }

    private lateinit var karoo: KarooSystemService
    private val consumers = mutableListOf<String>()
    /** The GPS consumer, added only while the rider allows the location and removed at once when not. */
    private var locationConsumer: String? = null
    private val _state = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> get() = _state
    /**
     * The consumers run on Binder threads, the tap and the settings on the main thread: every change of the
     * route, the positions, [manual] and [_state] happens under this lock (Gemini 8.A.1, 6/12/2026).
     */
    private val lock = Any()
    /** karoo-ext keeps the consumers across a reconnection and calls the connect callback again: subscribe once. */
    private var subscribed = false
    /** The Karoo's climbs last placed for this route: the same again is no work (Gemini 8.A.3). */
    private var lastKarooClimbs: List<ClimbSpan> = emptyList()

    private val _visible = MutableStateFlow<Set<String>?>(null)
    /** The data type ids on the ride page being shown; null = not known yet (everything draws). */
    val visible: StateFlow<Set<String>?> get() = _visible

    @Volatile private var routeKey = ""
    @Volatile private var routeLengthM: Double? = null
    @Volatile private var projection: Projection? = null
    @Volatile private var karooPosM: Double? = null
    @Volatile private var gpsPosM: Double? = null
    /** Set by a tap; forgotten when the automatic choice changes (a climb begins or ends). */
    @Volatile private var manual: Zoom? = null
    @Volatile private var lastAuto: Zoom = Zoom.WHOLE

    override val types by lazy { listOf(ProfileDataType(extension, state, visible)) + ClimbFieldDataType.all(extension, state, visible) }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.anpaiss.karoopanels.PanelNight.set(newConfig)
    }

    override fun onCreate() {
        super.onCreate()
        com.anpaiss.karoopanels.PanelNight.set(resources.configuration)   // the panels follow the Karoo's day and night
        instance = this
        karoo = KarooSystemService(applicationContext)
        karoo.connect { ok -> if (ok) subscribe() }
    }

    override fun onDestroy() {
        synchronized(lock) {
            consumers.forEach { runCatching { karoo.removeConsumer(it) } }
            consumers.clear()
            locationConsumer?.let { runCatching { karoo.removeConsumer(it) } }
            locationConsumer = null
        }
        karoo.disconnect()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Recording, paused or idle, for the climbs popup (it closes itself when recording resumes). */
    private val _rideState = MutableStateFlow<RideState>(RideState.Idle)
    val rideState: StateFlow<RideState> get() = _rideState

    @Volatile private var recording = false
    @Volatile private var speedMs = 0.0

    /**
     * "Paused" for the field = really standing: not recording AND not moving. Moving without recording
     * (KarooSim before the start, 14/11/2026: the tap opened the climbs list) taps through the zoom.
     */
    private fun updatePaused() {
        val p = !recording && speedMs < MOVING_MS
        if (p != _state.value.paused) _state.value = _state.value.copy(paused = p)
    }

    private fun subscribe() = synchronized(lock) {
        if (subscribed) return
        subscribed = true
        consumers += karoo.addConsumer(RideState.Params, { _ -> }, {}) { r: RideState ->
            synchronized(lock) {
                _rideState.value = r
                recording = r is RideState.Recording
                updatePaused()
            }
        }
        consumers += karoo.addConsumer(OnNavigationState.Params, { _ -> }, {}) { e: OnNavigationState -> synchronized(lock) { onNav(e.state) } }
        // miles and feet for the riders who chose them on the Karoo: the fields redraw with the next state
        consumers += karoo.addConsumer(UserProfile.Params, { _ -> }, {}) { p: UserProfile ->
            Units.set(p.preferredUnit.distance == UserProfile.PreferredUnit.UnitType.IMPERIAL,
                p.preferredUnit.elevation == UserProfile.PreferredUnit.UnitType.IMPERIAL)
        }
        // the page being shown: the fields draw only there (Gemini 8.A.2)
        consumers += karoo.addConsumer(ActiveRidePage.Params, { _ -> }, {}) { e: ActiveRidePage ->
            _visible.value = e.page.elements.map { it.dataTypeId }.toSet()
        }
        consumers += karoo.addConsumer(
            OnStreamState.StartStreaming(DataType.Type.DISTANCE_TO_DESTINATION), { _ -> }, {}
        ) { e: OnStreamState ->
            val v = (e.state as? StreamState.Streaming)?.dataPoint?.values?.get(DataType.Field.DISTANCE_TO_DESTINATION)
            synchronized(lock) {
                val len = routeLengthM
                // the distance left is the rider's place on the route: kept only with the rider's yes
                karooPosM = if (v != null && len != null && v >= 0 && Prefs.locationConsent(this)) (len - v).coerceIn(0.0, len) else null
                publish()
            }
        }
        // BetterETA's time to the next top, when it is installed (its own model, never the Karoo's times)
        consumers += karoo.addConsumer(
            OnStreamState.StartStreaming(BETTER_ETA_TOP), { _ -> }, {}
        ) { e: OnStreamState ->
            val v = (e.state as? StreamState.Streaming)?.dataPoint?.values
            val sec = v?.get(DataType.Field.SINGLE)
            val m = v?.get(TOP_M_FIELD)
            // the Karoo passes on only the main value of another extension's stream (14/11/2026: "top_m" never
            // arrived), so the metres to the top are a check when present, not a requirement
            // BetterETA's time comes from the rider's position too: kept only with the rider's yes
            synchronized(lock) {
                val ok = Prefs.locationConsent(this)
                _state.value = _state.value.copy(betterTop = if (ok && sec != null && sec >= 0 && sec.isFinite()) sec to (m ?: -1.0) else null)
            }
        }
        // speed: moving without recording (a ride not started yet, or KarooSim) still counts as riding for the tap
        consumers += karoo.addConsumer(
            OnStreamState.StartStreaming(DataType.Type.SPEED), { _ -> }, {}
        ) { e: OnStreamState ->
            synchronized(lock) {
                speedMs = (e.state as? StreamState.Streaming)?.dataPoint?.values?.get(DataType.Field.SPEED) ?: 0.0
                updatePaused()
            }
        }
        // the Karoo's instant grade, the value of its native Grade field (already smoothed by the Karoo)
        consumers += karoo.addConsumer(
            OnStreamState.StartStreaming(DataType.Type.ELEVATION_GRADE), { _ -> }, {}
        ) { e: OnStreamState ->
            val g = (e.state as? StreamState.Streaming)?.dataPoint?.values?.get(DataType.Field.ELEVATION_GRADE)
            synchronized(lock) { _state.value = _state.value.copy(gradePct = g?.takeIf { it.isFinite() }) }
        }
        updateLocationConsumer()
    }

    /** The GPS fix only while the rider allows it: the consumer is added on yes and removed on no. */
    private fun updateLocationConsumer() {
        val ok = Prefs.locationConsent(this)
        if (ok && locationConsumer == null) {
            locationConsumer = karoo.addConsumer(OnLocationChanged.Params, { _ -> }, {}) { e: OnLocationChanged ->
                synchronized(lock) {
                    // a fix already on its way when the rider said no is dropped
                    if (!Prefs.locationConsent(this)) return@addConsumer
                    val p = projection ?: return@addConsumer
                    gpsPosM = p.along(e.lat, e.lng, hintM = gpsPosM ?: karooPosM)
                    publish()
                }
            }
        } else if (!ok) locationConsumer?.let {
            runCatching { karoo.removeConsumer(it) }
            locationConsumer = null
        }
    }

    private fun onNav(nav: OnNavigationState.NavigationState) {
        val (line, elev, climbs, reversed, length) = when (nav) {
            is OnNavigationState.NavigationState.NavigatingRoute ->
                RouteData(nav.routePolyline.orEmpty(), nav.routeElevationPolyline.orEmpty(), nav.climbs, nav.reversed, nav.routeDistance)
            is OnNavigationState.NavigationState.NavigatingToDestination ->
                RouteData(nav.polyline.orEmpty(), nav.elevationPolyline.orEmpty(), nav.climbs, false, null)
            else -> RouteData("", "", emptyList(), false, null)
        }
        val climbSpans = climbs.map { ClimbSpan(it.startDistance, it.length, it.grade, it.totalElevation) }
        if (line.isBlank() || elev.isBlank()) {
            if (routeKey.isNotEmpty() && nav !is OnNavigationState.NavigationState.NavigatingRoute &&
                nav !is OnNavigationState.NavigationState.NavigatingToDestination) clearRoute()
            // another route with no elevation: nothing to draw, not the old route (Gemini 8.A.3)
            else if (routeKey.isNotEmpty() && line.isNotBlank() && !routeKey.startsWith("${line.hashCode()}/")) clearRoute()
            return   // a transient empty polyline while navigating keeps the route we have
        }
        val key = "${line.hashCode()}/${elev.hashCode()}/$reversed"
        if (key == routeKey) {
            // the Karoo's climbs as soon as it sends them (they win over ours); none yet: ours stay.
            // Placed once per new list, and published at once: the climb fields and the auto zoom see them now.
            if (climbSpans.isNotEmpty() && climbSpans != lastKarooClimbs) _state.value.profile?.let { p ->
                lastKarooClimbs = climbSpans
                _state.value = _state.value.copy(climbs = placeClimbs(climbSpans, p))
                publish()
            }
            return
        }
        routeKey = key
        lastKarooClimbs = climbSpans
        var samples = Polyline.distanceElevation(elev)
        var pts = Polyline.latLng(line)
        if (reversed && samples.isNotEmpty()) {
            val total = samples.last().first
            samples = samples.reversed().map { (total - it.first) to it.second }
            pts = pts.reversed()
        }
        val profile = Profile.of(samples)
        routeLengthM = length ?: profile?.totalM
        projection = if (pts.size >= 2) Projection(pts, routeLengthM) else null
        karooPosM = null; gpsPosM = null; manual = null
        // The Karoo's climbs when it has them; until it sends them (before the start, indoors) ours from the elevation
        val routeClimbs = profile?.let { placeClimbs(climbSpans, it) }.orEmpty()
        _state.value = ProfileState(profile = profile, climbs = routeClimbs, paused = _state.value.paused, gradePct = _state.value.gradePct)
        publish()
    }

    /** The Karoo's climbs placed on the route when they check out against its elevation, else ours. */
    private fun placeClimbs(karoo: List<ClimbSpan>, p: Profile): List<ClimbSpan> {
        val own = ClimbDetector.find(p.ele, p.stepM)
        // a climb of no length has no grade (0/0 in the fields, Gemini 8.A.4)
        return (ClimbDetector.align(karoo, own, p::elevationAt, p.totalM) ?: own).filter { it.lengthM > 0.0 }
    }

    private data class RouteData(
        val line: String, val elev: String,
        val climbs: List<OnNavigationState.NavigationState.Climb>,
        val reversed: Boolean, val length: Double?,
    )

    private fun clearRoute() {
        routeKey = ""; routeLengthM = null; projection = null; lastKarooClimbs = emptyList()
        karooPosM = null; gpsPosM = null; manual = null
        _state.value = ProfileState(paused = _state.value.paused, gradePct = _state.value.gradePct)
    }

    private fun publish() {
        // no yes from the rider: forget any position at once, the profile draws without the rider
        val located = Prefs.locationConsent(this)
        if (!located) { karooPosM = null; gpsPosM = null }
        val s = _state.value
        // never past the profile's end: it stops up to one step short of the Karoo's route length, and the dot
        // and the grade vanished in the last metres (Gemini 8.A.4)
        val pos = (karooPosM ?: gpsPosM)?.let { p -> s.profile?.let { p.coerceAtMost(it.totalM) } ?: p }
        // the climb near or under the rider, among the categories switched on in the app
        val climb = ZoomLogic.activeClimb(pos, s.climbs, Prefs.zoomCategories(this), Prefs.autoNearM(this))
        val auto = if (Prefs.autoZoom(this) && climb != null) Zoom.CLIMB else Zoom.WHOLE
        if (auto != lastAuto) { manual = null; lastAuto = auto }
        // a manual CLIMB with no climb near any more goes back to the whole route
        val m = manual?.let { if (it == Zoom.CLIMB && climb == null) Zoom.WHOLE else it }
        // the 10/5/2 km choice applies to the automatic climb view; a tapped CLIMB shows the whole climb
        _state.value = s.copy(posM = pos, zoom = m ?: auto, climb = climb, climbSpanM = if (m == null) Prefs.autoSpanM(this) else 0.0,
            smooth = Prefs.smooth(this), graphOnly = Prefs.graphOnly(this),
            betterTop = if (located) s.betterTop else null, locationOff = !located,
            // the climb fields count from the rider: without the position they would count from the start
            fields = if (located) ClimbFields.of(s.profile, s.climbs, pos, Prefs.zoomCategories(this)) else ClimbFields())
    }

    private fun total(s: ProfileState) = s.profile?.totalM ?: 0.0

    /** Whole route -> the climb (when one is near) -> 10 -> 5 -> 2 km -> whole route, skipping views longer than the route. */
    fun onTap() = synchronized(lock) {
        val s = _state.value
        val z = ZoomLogic.next(s.zoom, s.climb != null, total(s))
        manual = z
        _state.value = s.copy(zoom = z, climbSpanM = 0.0)
    }

    /** The app page changed a setting (auto zoom, look, or the location switch). */
    fun settingsChanged() = synchronized(lock) {
        if (subscribed) updateLocationConsumer()
        manual = null; publish()
    }
}
