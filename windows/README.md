# xearth for Windows

*Part of [xearth Millennium](../README.md), restored and ported by [Instinct](https://instinct.com/) with a happy human.*

One program, `xearth.exe`, with nothing to install. It draws with the original
xearth renderer and follows the sun, redrawing every five minutes.

Download `xearth-1.1-windows-x64.zip` from the
[Windows release](https://github.com/Mickey-Friends/xearth-millennium/releases/tag/windows-v1.1),
unzip it and run `xearth.exe`. It needs 64-bit Windows.

| | |
|---|---|
| Drag | turn the globe |
| Mouse wheel | zoom |
| Double click or Home | follow the sun again |
| F11 | full screen (Esc leaves it) |

The build is not code signed, so Windows SmartScreen may warn the first time:
choose "More info", then "Run anyway".

## Build

With MinGW-w64 and CMake:

```sh
cmake -S . -B build -G "MinGW Makefiles" -DCMAKE_BUILD_TYPE=Release \
  -DXEARTH_BUILD_CLI=OFF -DXEARTH_BUILD_WINDOWS_VIEWER=ON -DBUILD_TESTING=OFF
cmake --build build
```

xearth is by Kirk Lauritz Johnson; non-commercial and not-for-profit use only,
see [LICENSE](../LICENSE).
