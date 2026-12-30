#ifndef XEARTH_RENDER_H
#define XEARTH_RENDER_H

#include "frame.h"
#include <time.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef enum {
  XEARTH_ORTHOGRAPHIC, XEARTH_MERCATOR, XEARTH_CYLINDRICAL
} XEarthProjection;

typedef struct {
  double latitude, longitude;
  const char *label;           /* ASCII; the bitmap font has no accents */
} XEarthMarker;

typedef struct {
  int width, height;
  XEarthProjection projection;
  time_t time;                 /* Unix seconds; 0 samples the current time */
  int fixed_view;
  double latitude, longitude;  /* fixed view; otherwise follow the sun */
  int fixed_sun;
  double sun_latitude, sun_longitude;
  int grid, stars, markers, label, dither;
  const char *marker_file;     /* NULL uses the original built-in cities */
  double magnification;        /* original -mag; 0 means 1.0 */
  unsigned star_seed;          /* nonzero keeps the stars still between frames */
  const XEarthMarker *extra_markers;  /* drawn after the usual ones */
  int extra_marker_count;
} XEarthOptions;

/* These defaults match the original Xearth look. */
XEarthOptions xearth_options(void);

/* Call serially. On success the caller owns an RGB8 frame; on invalid
 * options returns 0 and leaves the existing frame alone. Supply a frame
 * initialized to {0} or previously returned by this function. The first
 * port still has the original fatal allocation/internal error behavior.
 * Markers and labels are composited already; displaying the frame takes
 * no X11 or PNG calls. */
int xearth_render_frame(const XEarthOptions *options, XEarthFrame *frame);

#ifdef __cplusplus
}
#endif
#endif
