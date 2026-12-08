<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://gist.githubusercontent.com/anpaiss/78cf5eb76ad50594402b9778008a00a8/raw/RouteProfile-card-dark.svg">
  <img alt="Downloads and latest release" src="https://gist.githubusercontent.com/anpaiss/78cf5eb76ad50594402b9778008a00a8/raw/RouteProfile-card-light.svg">
</picture>

# RouteProfile

> **Version 1.2.0** — install the APK from the [latest release](../../releases/latest/download/RouteProfile.apk).

> [!IMPORTANT]
> **Location is off until you turn it on.** After installing or updating to 1.2.0, open RouteProfile on the Karoo and turn on **Use my location** at the top of the app page. Your position says where you live and where you ride, so whether RouteProfile may use it is your choice, made knowingly. Until you turn it on, the profile is drawn without your position and the climb fields show "--". See [Privacy and location](#privacy-and-location).

The whole route on the map page, coloured by gradient, on the Hammerhead Karoo: where you are on it, and how many kilometres and metres of climbing are still to go.

![RouteProfile at the top of the map page: the climb ahead, 8.1 km, +778 m, 10 % (a simulated ride on the Menador)](docs/map.png)

## What's new in 1.2.0

**After updating, open RouteProfile on the Karoo and turn on "Use my location".** It starts switched off, also for those who update. Without it the profile of the route is still drawn, but without your position on it, and the climb fields show "--".

Why: your position says where you live and where you ride. Whether an extension may use it should be your choice, made knowingly, not something it takes for granted. So it starts off, and you decide.

- **Your location, your choice**: a "Use my location" switch at the top of the app. RouteProfile never saved or sent your position; now it also asks before using it. Turning it off asks first.

Updating keeps the settings.

## What's new in 1.1.0

- **Miles and feet** when the Karoo's profile is set to imperial: the profile, the climb fields, the climbs list, the zoom levels and the settings. The zoom levels keep their length (10, 5, 2 km) and show it in miles (6.2, 3.1, 1.2 mi).
- **A tap answers at once**: zoom and pause no longer wait up to 2 seconds.
- **Fixes**
  - Back on its page, the profile is drawn again at once; it could stay blank until the next change.
  - A new route without elevation clears the old profile instead of showing it.
  - The dot and the grade stay to the very end of the route.
  - The climb fields follow the light and dark mode; the climbs list says "in 30 m", not "in 0.0 km".
  - The profile is drawn only while its page is on screen, which saves battery.

Updating from 1.0.x keeps the settings.

## What it does

RouteProfile adds a data field, **Route profile**, made for the map page: the map keeps most of the screen, the profile of the route you are navigating sits in a full-width row **at the top** (see Install for why not at the bottom).

- **The whole route**, start to finish. The part you have ridden is grey; the part ahead is coloured by gradient: green below 3 %, yellow 3–6 %, orange 6–9 %, red 9–12 %, dark red from 12 %, blue downhill.
- **Where you are**: a dot and a vertical line, and beside the dot the **instant grade** of the stretch you are on (`8 %`, `−5 %` downhill), the value of the Karoo's own Grade field, in the same colours as the profile. It never covers the numbers at the top; with no grade from the Karoo it is not shown.
- **What is left**, top right: kilometres to the end of the route and metres of climbing still to do.
- **Auto zoom on climbs**: when a climb starts within 1 km (2 km or 500 m in Settings), and while you are on it, the field shows **that climb across its whole width**, start to top, with a small margin (3 % of its length, at least 50 m): a 2 km ramp and a 15 km pass both fill the cell. While you are still approaching it, the view starts at your position, so you see how far the climb is. Top left it reads **CLIMB · Cat 2** (the climb's category, see Settings). Top right: while you approach, the whole climb, e.g. `4.0 km · +320 m · 8 %`; once on it, what is left to the top, e.g. `1.8 km · +142 m · 8 %` (distance, ascent, average grade). After the top it goes back to the whole route and its numbers. You choose which climbs (see Settings).
- **Tap the field** to step through the views: whole route, the climb (when one is near or under you), the **next 10 km**, **5 km**, **2 km**, and back to the whole route. A view longer than the route is skipped (on a 7 km route: whole route, 5 km, 2 km). A tap wins until the next climb.
- No route loaded: the field says **No route**.
- **The climbs of the route, before the start or with the ride paused**: a tap on the field while you stand still (not recording and not moving) opens a list of the route's climbs, in route order, one row each: start km, category, length, ascent, average grade (`km 23.4  Cat 2  4.1 km  +330 m  8 %`). The row is coloured by category, the harder the hotter: grey uncategorized, green Cat 4, yellow Cat 3, orange Cat 2, red Cat 1, purple HC. The next climb is outlined with how far it is (`in 1.8 km`), the climbs done are dimmed with a ✓; at the bottom, what is still ahead (`Ahead: 3 climbs, +820 m`). It closes with CLOSE, or by itself when the ride records again. While recording or moving (also before the start, or in KarooSim), a tap only switches the zoom. **TEST POPUP: CLIMBS** in the app shows it with a sample route.

![Auto zoom: the climb ahead fitted to the cell, the dot still before its start](docs/climb.png)

It reads the route the Karoo is navigating (a route you follow, or a destination the Karoo routes you to) and the Karoo's own position along it; when the Karoo does not give one, the GPS fix is placed on the route line.

![A tap: the next 10 km](docs/zoom.png)

**On a data page** the field can take more room. In a tall cell (half a page, for example) the instant grade comes back **big** in the free space above the profile: top left on a climb, top right on a descent. When the profile leaves no room (a rolling route) it is left out.

![Half page: the grade, big, where the profile leaves room (field preview of the app: 11 % on a climb, −8 % downhill)](docs/half-page.png)

## Install

1. Download [`RouteProfile.apk`](../../releases/latest/download/RouteProfile.apk) from the latest release.
2. Sideload it onto the Karoo, for example with `adb install -r RouteProfile.apk`, or with the Hammerhead companion app.
3. In the Karoo profile editor open the **Map Page**, keep the fields at the top (the arrow button on the right of the fields moves them between top and bottom), and add **Route profile** (under RouteProfile) as the third field: the third field of the map page takes the whole width. It can also go alone, or on any data page.

   **On the map page, put it at the top, not at the bottom.** While navigating, the Karoo draws your position arrow low on the map, and a full-width field at the bottom covers it exactly: you would see the route but not where you are. An extension cannot move the Karoo's map cursor. At the top the only thing that can cover the field is a Karoo banner such as *ACQUIRING GPS…*, and only while it is shown.

![Route profile in the field picker, with its preview](docs/picker.png)

It is not on the Hammerhead app store, but once installed it appears in the Karoo **Extensions** library with its description, screenshots and version, and the Karoo checks there for a newer release. The APK is release-signed: new versions install over the old one, settings are kept.

## Settings

Open **RouteProfile** from the Karoo's app list.

- **Single climb fields**, drawn like the Karoo's own fields, for any data page: **To climb** (distance to the start of the next climb), **To top** (distance to the top of the climb you are on, or of the next one), **Up to top** (ascent still to do), **Grade to top** (average grade from here to the top). They count the climbs of the categories switched on for the auto zoom, and BigFields shows them in large digits.
- **Auto zoom on climbs**: on by default.
- **Zoom in before the climb**: 2 km, 1 km (default) or 500 m. On a route that goes up and down, 500 m keeps the field from staying zoomed between one climb and the next.
- **Smooth colours**: off by default (one colour per gradient class, in bands); on, the colour blends along the grade.
- **Graph only**: off by default; on, no top line (view, km and climb to go), the graph takes the whole field and the instant grade stays on the dot.
- **On a climb, show**: the whole climb (default), or only the next 10, 5 or 2 km of it, never past the top. Useful on a long pass: a 30 km climb across the whole cell shows little. A climb shorter than the choice is shown whole.
- **Zoom on these climbs**: one switch per climb category. The Karoo lists the climbs of a route but gives them no category, so RouteProfile gives them one by how much they climb (the Karoo's elevation gain of the climb, or length × grade when it has none). It is the usual length × average-grade score, which is 100 × the elevation gain:

  | Category | Climbs from | Example |
  |---|---|---|
  | Uncategorized | under 80 m of ascent | overpasses, short ramps (off by default) |
  | Cat 4 | 80 m | 1 km at 8 % |
  | Cat 3 | 160 m | 2 km at 8 % |
  | Cat 2 | 320 m | 4 km at 8 % |
  | Cat 1 | 640 m | 8 km at 8 % |
  | HC | 800 m | 10 km at 8 % |

- **FIELD PREVIEW**: the field drawn by its own code at the real sizes of the Karoo cells (map page top row: whole route, a climb fitted by the auto zoom, the next 10 km; a taller cell, a half cell, no route), with a sample route.

![The climbs popup](docs/climbs.png)

![The RouteProfile app](docs/app.png)

## Technical notes

- The elevation comes from the Karoo's route elevation polyline, which carries the distance along the route: resampled every 50 m, the drawing lightly smoothed (250 m); the climb still to do is counted on the unsmoothed samples.
- The colour bands are about one ninetieth of the window, never under 100 m: 100 m on a climb or the next 10 km, about 500 m on a 45 km route.
- The field is redrawn at most every 2 seconds, as one bitmap the size of its cell.
- Kilometres and metres, or miles and feet when the Karoo's profile is set to imperial.

## Privacy and location

RouteProfile asks before using your location. At the top of the app page, **Location** says what it does with it, and the **Use my location** switch is off until you turn it on.

- **On**: during a ride it uses your Karoo's position (its distance to the destination, or the GPS fix placed on the route line) to show where you are on the route's profile and to count the climb fields from there. If BetterETA is installed, its time to the top is shown with the climb.
- **Off** (the default, and at any time): it stops at once, without a restart. It no longer reads the GPS fix and forgets the position it had; the profile still shows, without the rider and with **LOCATION OFF** on its top line, and the climb fields show `--`.
- Your position stays on the Karoo: it is kept only in memory during the ride, never saved to a file and never sent anywhere. The app stores only your settings, and the time you turned the switch on.

## Is it safe?

- The code is all here, open source.
- `RouteProfile.apk` 1.1.0 on [VirusTotal](https://www.virustotal.com/gui/file/649e5e682ad3f9cb8efd07cfdbefe2538624b324d0e04969d42b93feb02bb55f): none of the 63 engines flag it.
- Its SHA-256 is `e271015a37ace2e5edad76beb24b872d31bd79924017eb6a00bac03e2cdef020`; compare it with the file you downloaded (`certutil -hashfile RouteProfile.apk SHA256` on Windows, `sha256sum RouteProfile.apk` elsewhere).
- The APK is built by GitHub Actions from the tagged source, with a signed provenance; each release's notes link its VirusTotal report. Check the provenance with `gh attestation verify RouteProfile.apk -R anpaiss/RouteProfile`.
- It asks for no permission and makes no network call: it only reads what the Karoo shares with extensions.

## Support

RouteProfile is free and open source, and will stay that way. If it made a ride better, you can [buy me a coffee on Ko-fi](https://ko-fi.com/anpaiss).

## License

MIT, see [LICENSE](LICENSE).

Built with [karoo-ext](https://github.com/hammerheadnav/karoo-ext) by Hammerhead, licensed under the Apache License 2.0.

RouteProfile is an independent project, not affiliated with or endorsed by SRAM or Hammerhead. Hammerhead and Karoo are trademarks of SRAM, LLC.

If you build on this code, or on its ideas, a mention is much appreciated: a link to this repository is enough.
