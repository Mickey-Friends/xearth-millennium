# xearth Millennium

xearth 1.1 carried into a new century: one renderer, the original's, with a
home for each system.

| System | Where | What you get |
|---|---|---|
| Linux and X11 | [linux/](linux/README.md) | the root window, or PNG files |
| macOS | [macos/](macos/README.md) | screensaver |
| Android | [android/](android/README.md) | screen saver and viewer |
| Windows | [windows/](windows/README.md) | viewer (new, not yet tried by a person) |

Shared by all of them: the renderer at the top of the tree, the
[design notes](DESIGN.md), the [looks](docs/looks.md) and the fidelity tests in
[tests/](tests).

Kirk Lauritz Johnson's xearth draws the Earth as it looks from space. This is
its original map and renderer, now with a CMake build and a PNG output that
works without an X server. The X11 root-window mode is still the default in
builds with X11 support.

## Build and run

Requires a C99 compiler, CMake 3.16 or later, and libpng 1.6 for the command
line program. For the X11 build, install the X11 and Xt development packages.

```sh
cmake -S . -B build
cmake --build build
./build/xearth                 # X11, updates the root window
```

To build the command line program on a machine without X11:

```sh
cmake -S . -B build-headless -DXEARTH_X11=OFF
cmake --build build-headless
TZ=UTC ./build-headless/xearth -png -size 800,600 -time 1734782400 \
  -pos 'fixed 36,-103' -nostars -grid -label > earth.png
```

`-png` writes one image to standard output. It uses the original dither and
built-in cities. Use `-nomarkers` to omit them or `-markerfile path` to replace
them. The [example marker file](tests/markers.txt) shows the format. The
optional `-label` adds the date, viewing position and sun position. Use
`-labelpos +5+5` for the top left, for example. Old scripts using `-ppm` and
`-gif` still work; those two formats behave as they did in 1.1, without overlays.
See [the manual source](xearth.man) for the rest of the options.

To build only the frame renderer, use `-DXEARTH_BUILD_CLI=OFF`. It needs neither
X11 nor libpng. See [DESIGN.md](DESIGN.md) for the frame API and regression tests.

## macOS screensaver

The optional native `.saver` bundle uses the same renderer without X11 or
libpng. [Download the macOS ZIP from GitHub Releases](https://github.com/Mickey-Friends/xearth-millennium/releases),
or see the [macOS build and install instructions](macos/README.md).

## Android

A screen saver and viewer drawn by the same renderer: the classic globe, orange
night and Tektronix vector looks, and a Nixie tube clock.
[Download the APK](https://github.com/Mickey-Friends/xearth-millennium/releases/tag/android-v1.1).
See [android/README.md](android/README.md) to install or build it, and
[how the colors and styles were chosen](docs/looks.md).

## History and license

This repository is a fork of Greg Hewgill's
[collection of xearth releases](https://github.com/ghewgill/xearth). Our work
starts from its "Version 1.1" commit, and his later additions stay on the
`master` branch. The commit tagged `upstream-1.1` is the exact source tree from the
[xearth 1.1 distribution](https://xearth.org/). The original [README](README),
[HISTORY](HISTORY) and [INSTALL](INSTALL) describe the historical release;
use this page for current build instructions.

Copyright (C) 1989, 1990, 1993-1995, 1999 Kirk Lauritz Johnson. Parts as
marked: Copyright (C) 1989, 1990, 1991 Jim Frost; Copyright (C) 1992 Jamie
Zawinski. Permission to use, copy, modify and freely distribute xearth for
non-commercial and not-for-profit purposes is granted without fee, provided
that both the copyright notice and permission notice appear in all copies and
supporting documentation. [Full original notice](LICENSE); the bundled bitmap
font has [separate terms](third_party/ADOBE-FONT-LICENSE.txt).
