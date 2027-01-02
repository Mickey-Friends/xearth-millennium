# xearth for Android

*Part of [xearth Millennium](../README.md), restored and ported by [Instinct](https://instinct.com/) with a happy human.*

One app, three ways to see the globe, all drawn by the same C renderer as the
rest of this tree. [How the colors and styles were chosen](../docs/looks.md).

## Install

Download `xearth-1.5-android.apk` from
[the latest Android release](https://github.com/Mickey-Friends/xearth-millennium/releases/tag/android-v1.5),
open it on the phone and allow installing from that source when asked. Android
8.0 or newer. It is not from the Play Store, so Play Protect may warn. The app
asks for one permission, network access,
and uses it only if you turn satellites, Starlink, planes or one of the other
fed layers on.

If you had a test build, uninstall it first: the release is signed with a
different key, and your choices and added places start fresh.

## What is in it

- **Clock.** The screen saver shows the time in four Nixie tubes, 24 hour, below
  the globe (beside it when the phone lies on its side). Turn it off with
  Customize on the screen saver's card. `tools/make_nixie.py` draws the tubes and
  the glowing colon lamps.
- **Screen saver.** Settings > Display & touch > Screen saver, choose xearth.
  It orbits the globe, tilted 30 degrees, one lap a minute (or every
  five minutes, or held still under the sun: the card's settings), and ends on a touch.
- **Live wallpaper.** "Set as live wallpaper" in the app's menu or under "Looks
  and motion". The globe orbits behind the home screen, one lap a minute with
  the satellites wiggling, or one lap in five minutes, or held still (by
  default with day and night both in view). It draws only while it can be seen,
  and Battery Saver holds it still. It has no beam sweep in the vector looks.
  "Wallpaper motion" and "Screen saver motion" are separate settings.
- **Twinkle.** Four ways for the satellites to move in the viewer and screen
  saver: wiggle (the default), wiggle with a rare glint, energy that follows
  each satellite's estimated brightness, or a smooth drift. The brightness one
  fetches radar sizes from CelesTrak. The wallpaper only wiggles.
- **Defaults.** Classic color in a lit room, orange Tektronix in a dark one,
  following the room's light, a one minute orbit, the clock on, accurate stars
  and satellites on (so a new install fetches from CelesTrak).
- **Looks.** Classic color, orange night, and green or orange "Tektronix" vector
  drawings. Choose one for a lit room and one for a dark room (drawn dimmer);
  the light sensor switches between them, or hold either one. The screen saver
  and the viewer both follow. Set under "Looks and motion" in the app's menu, or
  Customize on the screen saver's card.
- **Tektronix drawing.** Coastlines are straight strokes, faint along the middle
  and bright at their ends and sharp corners, as a moving beam leaves them. When
  one of these looks appears, the beam draws the globe stroke by stroke (a touch
  in the viewer skips it), then keeps going over it. A look of an era, not an emulation of a particular
  tube.
- **Stars.** None, old school (xearth's random dots) or accurate (the default):
  the 5,070 stars to magnitude 6 where they really are, behind the globe, from
  the [HYG database](https://codeberg.org/astronexus/hyg) by David Nash
  (CC BY-SA 4.0). The sky takes in about 80 degrees across and turns as you do.
- **Satellites.** On by default: about 150 of the brightest,
  with the space stations ISS and CSS named. Orbits come from
  [CelesTrak](https://celestrak.org/), fetched at most every 6 hours and only
  while this is on; positions are worked out on the phone (SGP4). Orbits more
  than two weeks old are not drawn.
  The crosses twinkle: home, down a pixel, over one, home, each on its own beat.
- **Starlink.** Its own switch, off by default: the whole fleet, about 11,000
  satellites, as tiny dim dots that don't twinkle. About 2 MB from CelesTrak,
  at most every 12 hours.
- **Planes.** Off by default. Short pale blue strokes pointing where each plane
  is heading, from [adsb.lol](https://adsb.lol/) (ODbL 1.0). It only answers for
  circles about 460 km in radius, so you see planes around your added places and
  ten busy cities, **not the whole world**. Fetched every 20 minutes while on
  screen, at most 450 requests a day; planes glide along their course between.
- **More on the globe.** Each off by default, each with its own shape so they
  read apart even in the one-color looks:

  | Layer | Shape | From |
  | --- | --- | --- |
  | Earthquakes, magnitude 2.5+, past day | ring, bigger for stronger | USGS, public domain |
  | Storms | hurricane sign and track dots | NASA EONET |
  | Wildfires | solid triangle | NASA EONET (a partial list, mostly US) |
  | Ships, Finnish waters only | hollow box | Fintraffic / digitraffic.fi, CC BY 4.0 |
  | Trains, Finland only | two short rails | Fintraffic / digitraffic.fi, CC BY 4.0 |
  | Sun, Moon, planets | disc with rays, crescent, named diamonds | calculated on the phone |

  The Sun, Moon and planets are marked where they are straight overhead.
- **Viewer.** Open xearth. Drag to turn the globe, pinch to zoom, double tap to
  go back to following the sun.
- **Buttons, bottom right.** Re-center returns to the sun view. The plus adds a
  place by name ("Edmonton", "Portland, OR") or coordinates (decimal, or
  degrees, minutes and seconds): the globe turns to it and keeps its label, in
  the screen saver too. "Remove my places" is in the menu. Names are searched
  on the phone, among places of 15,000 people or more.

Place data is from [GeoNames](https://www.geonames.org/), CC BY 4.0;
`tools/make_places.py` rebuilds it.

Menu names above are from a Pixel; other phones may word them differently.

## Build

Needs JDK 17 and an Android SDK with platform 36, NDK 28.2 and CMake 3.22.1.

    cd android
    sh gradlew assembleDebug
    adb install app/build/outputs/apk/debug/app-debug.apk

A release build is signed only when the key is supplied from outside the tree:

    XEARTH_KEYSTORE=/path/to/key.p12 XEARTH_KEYSTORE_PASSWORD_FILE=/path/to/pass \
        sh gradlew assembleRelease

The license notices are inside the app under "About and licenses". xearth may be
used and shared for non-commercial and not-for-profit purposes only; see
[LICENSE](../LICENSE).
