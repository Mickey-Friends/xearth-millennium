# World clock widget (preview)

A small Android widget showing the time in a few places, each with an optional
nickname. Two layouts to start: a horizontal strip and a vertical list.

The times are Android's own TextClock, so they tick without waking the app.

Build from the repository root (uses the wrapper in android/):

    sh android/gradlew -p worldclock testDebugUnitTest assembleDebug
