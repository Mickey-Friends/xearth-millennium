# World clock widget (preview)

A small Android widget showing the time in a few places, each with an optional
nickname. Two layouts to start: a horizontal strip and a vertical list.

The times are Android's own TextClock, so they tick without waking the app.

Build from the repository root (uses the wrapper in android/):

    sh android/gradlew -p worldclock testDebugUnitTest assembleDebug

City and ZIP code lookup works offline, with data from [GeoNames](https://www.geonames.org/) (CC BY 4.0): places of 15,000 people or more worldwide, and US ZIP codes. Other countries' postal codes are not included. Rebuild with `tools/make_cities.py`.
