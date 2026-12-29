# xearth for macOS Screen Saver

The `.saver` bundle uses Apple's `ScreenSaverView`. It draws today's globe and
original city markers with the shared C core, and updates every five minutes,
like the X11 original. The plug-in does not run a separate process, require
network access, or link to X11 or libpng. The default view follows the sun.
This first native host uses the original defaults and has no Options panel.

## Build locally

On a Mac with the Xcode command-line tools and CMake 3.16 or newer:

```sh
cmake -S . -B build-saver -DCMAKE_BUILD_TYPE=Release \
  -DXEARTH_BUILD_CLI=OFF -DXEARTH_BUILD_MACOS_SAVER=ON
cmake --build build-saver
ctest --test-dir build-saver --output-on-failure
```

The result is `build-saver/screensaver/xearth.saver`. The bundle is natively
built for the Mac running the build. The default single-config CMake generator
puts it at that path; multi-config generators add a configuration directory.
The smoke test opens the bundle, checks the principal class and bundled
license notices, and paints preview and wide views into off-screen bitmaps.
The native tests passed on macOS 15 on both Apple Silicon and Intel.
For inspection, the test saves the preview bitmap as `build-saver/macos/xearth-saver-smoke.png`.

## Try it on your Mac

1. Open the `.saver` you built in Finder and follow the installation prompt
   for your user. If Finder does not offer to install it, copy it into
   `~/Library/Screen Savers/` and reopen System Settings.
2. Search System Settings for **Screen Saver**, look for **xearth** in the
   third-party choices, and try the preview. Also test starting the actual
   saver and dismissing it; an off-screen test cannot exercise those host steps.
3. To uninstall, remove `xearth.saver` from `~/Library/Screen Savers/` and
   select another screen saver.

This is a local source build, not a Developer ID-signed and notarized download.
No system security settings should be changed. Recent macOS versions have
[reported differences](https://github.com/AerialScreensaver/ScreenSaverMinimal)
in how they host third-party screen savers, especially previews and multiple
displays. A build and bundle smoke test do not establish those behaviors.

Read the [original xearth license](../LICENSE) and the [bitmap font notice](../third_party/ADOBE-FONT-LICENSE.txt).
Both are included in the bundle.
