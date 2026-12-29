#ifndef XEARTH_TEK_H
#define XEARTH_TEK_H

#include "xearth_render.h"

/* A storage-tube drawing of the same globe: glowing coastline vectors and the
 * rim, green or amber. Reads the size, fixed view and magnification; gain
 * scales the light (1 for a lit room). */
int xearth_tek_frame(const XEarthOptions *options, XEarthFrame *frame,
                     int amber, double gain);

#endif
