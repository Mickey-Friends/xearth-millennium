#ifndef XEARTH_TEK_H
#define XEARTH_TEK_H

#include "xearth_render.h"

/* A storage-tube drawing of the same globe: glowing coastline vectors and the
 * rim, green or amber. Reads the size, fixed view and magnification; gain
 * scales the light (1 for a lit room). drawn places the beam: below 0 there is
 * none; from 0 to 1 it is that far through the first drawing; past 1 the
 * picture is whole and the fraction says where the beam is retracing it. */
int xearth_tek_frame(const XEarthOptions *options, XEarthFrame *frame,
                     int amber, double gain,
                     double drawn);

#endif
