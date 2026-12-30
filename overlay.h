#ifndef XEARTH_OVERLAY_H
#define XEARTH_OVERLAY_H

#include "frame.h"
#include "xearth_render.h"

#define LABEL_LEFT_FLUSH 1
#define LABEL_TOP_FLUSH 2

typedef enum { OVERLAY_BLACK, OVERLAY_WHITE, OVERLAY_HIGHLIGHT } OverlayInk;
typedef struct { int left, right, ascent, descent; } TextBounds;
typedef struct {
  void *context;
  int ascent, descent;
  TextBounds (*measure)(void *context, const char *text);
  void (*text)(void *context, OverlayInk ink, int x, int y, const char *text);
  void (*ring)(void *context, OverlayInk ink, int x, int y, int radius);
} OverlayPainter;

/* Both painters use the same marker order, projection, text alignment, and
 * outline. X11 supplies its server font; the RGB painter supplies a bitmap. */
void xearth_overlays(const OverlayPainter *p, int x, int y, int align);
/* Set by the frame API for the duration of one frame. */
extern const XEarthMarker *xearth_extra_markers;
extern int xearth_extra_marker_count;
void xearth_frame_overlays(XEarthFrame *frame, int x, int y, int align);
#endif
