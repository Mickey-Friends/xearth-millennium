# xearth on Linux and X11

*Part of [xearth Millennium](../README.md), restored and ported by [Instinct](https://instinct.com/) with a happy human.*

This is where xearth began, so its code lives at the top of the tree: `xearth.c`
(the command line program) and `x11.c`, on the shared renderer.

```sh
cmake -S . -B build
cmake --build build
./build/xearth            # draws on the X11 root window
```

Needs CMake 3.16, libpng 1.6 and the X11 and Xt development packages. The
[main README](../README.md) covers PNG output and building without X11.
