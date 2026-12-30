# xearth for macOS Screen Saver

*Part of [xearth Millennium](../README.md), restored and ported by [Instinct](https://instinct.com/) with a happy human.*

The `.saver` bundle uses Apple's `ScreenSaverView`. It draws today's globe and
original city markers with the shared C core, and updates every five minutes,
like the X11 original. The plug-in does not run a separate process, require
network access, or link to X11 or libpng. The default view follows the sun.
This first native host uses the original defaults and has no Options panel.

## Download and install

1. In [GitHub Releases](https://github.com/Mickey-Friends/xearth-millennium/releases), download
   `xearth-1.1-macos-universal.zip`. The same ZIP contains Apple Silicon and
   Intel code; it targets macOS 15 or later. The `.sha256` file is optional for
   checking that your download matches the published ZIP.
2. Open the ZIP in Finder, then double-click the extracted `xearth.saver`.
   If Finder offers to install it, choose installation for your user. If it
   does not offer installation, copy `xearth.saver` to `~/Library/Screen Savers/`
   and reopen System Settings.
3. The download is ad-hoc signed, **not Developer ID-signed or notarized**.
   macOS may block the initial attempt because it cannot verify the developer.
   If you trust this exact download and macOS offers **Open Anyway** after
   the block, use **System Settings > Privacy & Security** to allow this
   specific item, then confirm the prompt. See [Apple's instructions](https://support.apple.com/en-us/102445).
   If that option is not available for the bundle, don't change your system-wide
   security settings. Try a local source build instead; it does not guarantee
   that a given macOS version will load third-party savers.
4. Search System Settings for **Screen Saver**, choose **xearth** from the
   third-party choices, and try the preview and a real start and dismissal.

To uninstall, remove `xearth.saver` from `~/Library/Screen Savers/` and select
another screensaver. Native compile and off-screen tests passed on macOS 15 on
both Apple Silicon and Intel. Full-screen activation, previews, and multiple
monitors depend on the macOS host. See [reported host differences](https://github.com/AerialScreensaver/ScreenSaverMinimal).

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

The local bundle can be installed using the same Finder or per-user folder
steps as above.

Read the [original xearth license](../LICENSE) and the [bitmap font notice](../third_party/ADOBE-FONT-LICENSE.txt).
Both are included in the bundle.
