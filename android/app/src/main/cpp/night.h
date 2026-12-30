#ifndef XEARTH_NIGHT_H
#define XEARTH_NIGHT_H

#include "xearth_render.h"

/* A dim amber globe for a dark room: no labels, a few faint stars, coasts
 * that stay readable on the night side. Same calling rules as
 * xearth_render_frame(); only the size, view, sun, magnification and star seed
 * are read, and the view and sun must be fixed. */
int xearth_night_frame(const XEarthOptions *options, XEarthFrame *frame);

#endif
