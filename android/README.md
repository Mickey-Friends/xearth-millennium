# xearth for Android

One app, two ways to see the globe, both drawn by the same C renderer as the
rest of this tree.

- **Screen saver.** Settings > Display & touch > Screen saver, choose xearth.
  It orbits the globe, tilted 30 degrees, one lap every five minutes (or every
  minute, or held still under the sun: the card's settings), and ends on a touch.
  In a dark room it turns to a dim amber globe without labels (also settable to
  always or never). Android
  starts it only while charging or docked, after the screen times out on its
  own (not when you press Power).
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

Android 8.0 or newer. The license notices are inside the app under
"About and licenses".
