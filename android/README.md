# xearth for Android

One app, two ways to see the globe, both drawn by the same C renderer as the
rest of this tree. [How the colors and styles were chosen](../docs/looks.md).

- **Clock.** The screen saver shows the time in four Nixie tubes, 24 hour, below
  the globe (beside it when the phone lies on its side). Turn it off with
  Customize on the screen saver's card. `tools/make_nixie.py` draws the tubes.
- **Screen saver.** Settings > Display & touch > Screen saver, choose xearth.
  It orbits the globe, tilted 30 degrees, one lap every five minutes (or every
  minute, or held still under the sun: the card's settings), and ends on a touch.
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
