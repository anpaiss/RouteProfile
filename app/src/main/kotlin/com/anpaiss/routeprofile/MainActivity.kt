package com.anpaiss.routeprofile

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * The app page: what the field does, the auto-zoom switch and the FIELD PREVIEW drawn by the
 * real renderer at the Karoo 3 cell sizes (full-width top row of the map page, a taller
 * cell, and a half cell).
 */
class MainActivity : Activity() {

    private val d by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * d).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
        fun text(s: String, size: Float, bold: Boolean = false) = TextView(this).apply {
            text = s; textSize = size; setTextColor(0xFF1A1A1A.toInt()); if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(4))
        }
        col.addView(text("RouteProfile", 26f, bold = true))

        // First on the page: the rider decides before the position is ever used
        col.addView(text("Location", 18f, bold = true).apply { setPadding(0, dp(8), 0, dp(2)) })
        col.addView(text("RouteProfile needs your permission. During a ride it uses your Karoo's position (its distance to the " +
            "destination, or the GPS fix placed on the route line) to show where you are on the profile of the route you load, " +
            "and to count the climb fields from there. If BetterETA is installed, its time to the top is shown with the climb. " +
            "Your position stays on the Karoo and is not saved or sent anywhere. Turn this off at any time: RouteProfile stops " +
            "using your position at once (the profile still shows, without your place on it).", 14f))
        val locationStatus = text("", 13f)
        fun showLocationStatus(on: Boolean) {
            locationStatus.text = if (on) "On since " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                .format(java.util.Date(Prefs.locationConsentAt(this))) + "."
            else "Off: your position is not used."
        }
        fun setLocation(on: Boolean) {
            Prefs.setLocationConsent(this, on)
            // off: the extension drops the GPS consumer and forgets the position at once
            RouteProfileExtension.instance?.settingsChanged()
            showLocationStatus(on)
        }
        col.addView(Switch(this).apply {
            text = "Use my location"; textSize = 17f
            isChecked = Prefs.locationConsent(this@MainActivity)
            setPadding(0, dp(8), 0, dp(2))
            lateinit var onChanged: android.widget.CompoundButton.OnCheckedChangeListener
            onChanged = android.widget.CompoundButton.OnCheckedChangeListener { _, on ->
                if (on) { setLocation(true); return@OnCheckedChangeListener }
                // The rider confirms first; cancelled, the switch goes back on and nothing changes
                fun keepOn() { setOnCheckedChangeListener(null); isChecked = true; setOnCheckedChangeListener(onChanged) }
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("Turn off location?")
                    .setMessage("The route profile stays, but without where you are on it, and the climb fields show \"--\" " +
                        "until you turn it on again. Your position is never saved, so nothing is deleted.")
                    .setPositiveButton("Turn off") { _, _ -> setLocation(false) }
                    .setNegativeButton("Keep it on") { _, _ -> keepOn() }
                    .setOnCancelListener { keepOn() }
                    .show()
            }
            setOnCheckedChangeListener(onChanged)
        })
        showLocationStatus(Prefs.locationConsent(this))
        col.addView(locationStatus)
        col.addView(text("The whole route's elevation, coloured by gradient, with where you are and the distance and climb still to go. " +
            "Put \"Route profile\" in the top row of the map page, full width (add it as the third field, or alone): at the bottom it would cover your position arrow. " +
            "Tap the field: whole route, the climb (when one is near), next ${Units.span(10_000.0)}, ${Units.span(5_000.0)}, ${Units.span(2_000.0)}, whole route again; before the start or with the ride paused, the list of the climbs.", 15f))

        val sw = Switch(this).apply {
            text = "Auto zoom on climbs"; textSize = 17f
            isChecked = Prefs.autoZoom(this@MainActivity)
            setPadding(0, dp(12), 0, dp(4))
        }
        col.addView(sw)
        col.addView(text("On: when a climb is near, and while you are on it, the field zooms on that climb, then shows the whole route again. " +
            "A tap always switches; the automatic choice takes over again at the next climb.", 13f))

        col.addView(text("Zoom in before the climb", 15f, bold = true).apply { setPadding(0, dp(12), 0, dp(2)) })
        val nears = listOf(2_000.0, 1_000.0, 500.0).map { it to Units.span(it) }
        val nearGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        nears.forEachIndexed { i, (m, label) ->
            nearGroup.addView(RadioButton(this).apply {
                id = 200 + i; text = label; textSize = 15f
                isChecked = Prefs.autoNearM(this@MainActivity) == m
                isEnabled = sw.isChecked
            })
        }
        nearGroup.setOnCheckedChangeListener { _, id ->
            Prefs.setAutoNearM(this@MainActivity, nears[id - 200].first)
            RouteProfileExtension.instance?.settingsChanged()
        }
        col.addView(nearGroup)
        col.addView(text("On a route that goes up and down, ${Units.span(500.0)} keeps the field from staying zoomed between one climb and the next.", 13f))

        col.addView(text("On a climb, show", 15f, bold = true).apply { setPadding(0, dp(12), 0, dp(2)) })
        val spans = listOf(0.0 to "Whole climb") + listOf(10_000.0, 5_000.0, 2_000.0).map { it to Units.span(it) }
        val spanGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        spans.forEachIndexed { i, (m, label) ->
            spanGroup.addView(RadioButton(this).apply {
                id = 100 + i; text = label; textSize = 15f
                isChecked = Prefs.autoSpanM(this@MainActivity) == m
                isEnabled = sw.isChecked
            })
        }
        spanGroup.setOnCheckedChangeListener { _, id ->
            Prefs.setAutoSpanM(this@MainActivity, spans[id - 100].first)
            RouteProfileExtension.instance?.settingsChanged()
        }
        col.addView(spanGroup)
        col.addView(text("${Units.span(10_000.0)}, ${Units.span(5_000.0)} or ${Units.span(2_000.0)}: on a long climb (a ${Units.span(30_000.0)} pass) that much of the road ahead, never past the top. A climb shorter than that is shown whole.", 13f))

        col.addView(text("Zoom on these climbs", 15f, bold = true).apply { setPadding(0, dp(12), 0, dp(2)) })
        col.addView(text("A climb's category goes by how much it climbs.", 13f))
        val catSwitches = ClimbCategory.entries.map { cat ->
            Switch(this).apply {
                text = cat.description; textSize = 16f
                isChecked = Prefs.zoomOn(this@MainActivity, cat)
                isEnabled = sw.isChecked
                setPadding(dp(12), dp(6), 0, dp(6))
                setOnCheckedChangeListener { _, on ->
                    Prefs.setZoomOn(this@MainActivity, cat, on)
                    RouteProfileExtension.instance?.settingsChanged()
                }
            }.also { col.addView(it) }
        }
        sw.setOnCheckedChangeListener { _, on ->
            Prefs.setAutoZoom(this@MainActivity, on)
            catSwitches.forEach { it.isEnabled = on }
            for (i in 0 until spanGroup.childCount) spanGroup.getChildAt(i).isEnabled = on
            for (i in 0 until nearGroup.childCount) nearGroup.getChildAt(i).isEnabled = on
            RouteProfileExtension.instance?.settingsChanged()
        }

        col.addView(text("Look", 15f, bold = true).apply { setPadding(0, dp(12), 0, dp(2)) })
        col.addView(text("Fields style (the same in every extension of ours): Panels and Background panel white by day, black at night as the Karoo; Classic the look before.", 13f))
        col.addView(android.widget.Spinner(this).apply {
            val styles = com.anpaiss.karoopanels.PanelStyle.entries
            adapter = android.widget.ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, styles.map { it.label })
            setSelection(styles.indexOf(Prefs.style(this@MainActivity)), false)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    Prefs.setStyle(this@MainActivity, styles[position]); recreate()   // the preview below in the new look
                }
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            }
        })
        col.addView(Switch(this).apply {
            text = "Smooth colours"; textSize = 16f
            isChecked = Prefs.smooth(this@MainActivity)
            setPadding(dp(12), dp(6), 0, dp(6))
            setOnCheckedChangeListener { _, on -> Prefs.setSmooth(this@MainActivity, on); RouteProfileExtension.instance?.settingsChanged() }
        })
        col.addView(text("Off: one colour per gradient class, in bands. On: the colour blends along the grade (orange turning red as it steepens).", 13f))
        col.addView(Switch(this).apply {
            text = "Graph only"; textSize = 16f
            isChecked = Prefs.graphOnly(this@MainActivity)
            setPadding(dp(12), dp(6), 0, dp(6))
            setOnCheckedChangeListener { _, on -> Prefs.setGraphOnly(this@MainActivity, on); RouteProfileExtension.instance?.settingsChanged() }
        })
        col.addView(text("No top line (view, distance and climb to go): the graph takes the whole field, the instant grade stays on the dot.", 13f))

        col.addView(text("Climbs popup", 15f, bold = true).apply { setPadding(0, dp(12), 0, dp(2)) })
        col.addView(text("Before the start or with the ride paused, a tap on the field lists the route's climbs, coloured by category, the next one highlighted. " +
            "It closes with CLOSE or when the ride records again.", 13f))
        col.addView(android.widget.Button(this).apply {
            text = "TEST POPUP: CLIMBS"
            setOnClickListener {
                startActivity(android.content.Intent(this@MainActivity, ClimbsActivity::class.java).putExtra(ClimbsActivity.EXTRA_SAMPLE, true))
            }
        })

        col.addView(text("FIELD PREVIEW", 17f, bold = true).apply { setPadding(0, dp(18), 0, dp(4)) })
        col.addView(text("Sample route, rider at ${Units.longUnit} ${String.format(java.util.Locale.US, "%.1f", Units.long(14_500.0))}. Sizes of the Karoo 3 cells.", 13f))
        fun preview(label: String, s: ProfileState, w: Int, h: Int) {
            col.addView(text(label, 13f))
            // the real cell size, scaled to the column (the Karoo screen is 480 px, the column a bit less)
            val colW = resources.displayMetrics.widthPixels - dp(32)
            val shownW = if (w >= 400) colW else w * colW / 478
            col.addView(ImageView(this).apply {
                setImageBitmap(ProfileRenderer.render(s, w, h, d, ProfileRenderer.Ink(
                    Prefs.style(this@MainActivity).isPanel && !com.anpaiss.karoopanels.PanelTheme.isNight(resources.configuration))))
                scaleType = ImageView.ScaleType.FIT_XY
            }, LinearLayout.LayoutParams(shownW, shownW * h / w).apply { bottomMargin = dp(8) })
        }
        preview("Map page, top row (478×126): whole route", ProfileState.sample(Zoom.WHOLE), 478, 126)
        preview("Auto zoom, approaching a climb: the whole climb fitted to the cell", ProfileState.sample(Zoom.CLIMB), 478, 126)
        preview("On the climb: what is left to the top", ProfileState.sample(Zoom.CLIMB, atM = 17_000.0), 478, 126)
        preview("On the long climb, auto zoom set to ${Units.span(2_000.0)}", ProfileState.sample(Zoom.CLIMB, atM = 5_000.0).let { it.copy(climb = it.climbs[0], climbSpanM = 2_000.0) }, 478, 126)
        preview("A tap with no climb near: next ${Units.span(10_000.0)}", ProfileState.sample(Zoom.AHEAD_10), 478, 126)
        preview("Smooth colours", ProfileState.sample(Zoom.WHOLE).copy(smooth = true), 478, 126)
        preview("Graph only", ProfileState.sample(Zoom.WHOLE).copy(graphOnly = true), 478, 126)
        preview("Graph only, smooth colours", ProfileState.sample(Zoom.WHOLE).copy(graphOnly = true, smooth = true), 478, 126)
        preview("Downhill: the instant grade in blue, with its sign", ProfileState.sample(Zoom.WHOLE, atM = 26_000.0).copy(gradePct = -8.0), 478, 126)
        preview("Taller cell (478×212)", ProfileState.sample(Zoom.WHOLE), 478, 212)
        preview("Half cell (238×126)", ProfileState.sample(Zoom.WHOLE), 238, 126)
        preview("Half page (478×410), on a climb: the grade again, big, where the profile leaves room", ProfileState.sample(Zoom.CLIMB, atM = 17_000.0).copy(gradePct = 11.0), 478, 410)
        preview("Full page (478×642): drawn with half the bytes, as on the Karoo", ProfileState.sample(Zoom.CLIMB), 478, 642)
        preview("Half page, downhill: the big grade on the right", ProfileState.sample(Zoom.WHOLE, atM = 26_000.0).copy(gradePct = -8.0), 478, 410)
        preview("No route", ProfileState(), 478, 126)

        setContentView(ScrollView(this).apply { addView(col, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)); setBackgroundColor(0xFFF4F2EE.toInt()) })
    }
}
