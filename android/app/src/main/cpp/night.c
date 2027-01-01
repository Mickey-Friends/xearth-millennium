/* The renderer draws an evenly lit map, which says what is land; this recolors
 * it and lays the true day and night over it. */
#include "night.h"
#include <math.h>
#include <stdlib.h>

#define RADIANS (3.14159265358979323846 / 180)
#define STARS 35

enum { SPACE, WATER, LAND };

static void direction(double lat, double lon, double v[3])
{
  v[0] = sin(lon * RADIANS) * cos(lat * RADIANS);
  v[1] = sin(lat * RADIANS);
  v[2] = cos(lon * RADIANS) * cos(lat * RADIANS);
}

static double dot(const double a[3], const double b[3])
{
  return a[0]*b[0] + a[1]*b[1] + a[2]*b[2];
}

int xearth_night_frame(const XEarthOptions *o, XEarthFrame *frame)
{
  XEarthOptions map = *o;
  double sun[3], forward[3], east[3], north[3], in_view[3];
  unsigned char *kind;
  int w, h;

  if (!o->fixed_view || !o->fixed_sun)
    return 0;
  map.projection = XEARTH_ORTHOGRAPHIC;
  map.sun_latitude = o->latitude;
  map.sun_longitude = o->longitude;
  map.markers = map.stars = map.label = map.grid = map.dither = 0;
  map.extra_marker_count = 0;
  map.extra_markers = NULL;
  if (!xearth_render_frame(&map, frame))
    return 0;

  w = frame->width;
  h = frame->height;
  kind = malloc((size_t) w * h);
  if (!kind)
    return 0;
  for (int y = 0; y < h; y++)
  {
    const unsigned char *p = frame->pixels + (size_t) y * frame->stride;
    for (int x = 0; x < w; x++, p += 3)
      kind[y*w + x] = p[1] > p[2] ? LAND : p[2] > p[1] ? WATER : SPACE;
  }

  /* the sun as seen from the viewpoint */
  direction(o->latitude, o->longitude, forward);
  east[0] = cos(o->longitude * RADIANS);
  east[1] = 0;
  east[2] = -sin(o->longitude * RADIANS);
  north[0] = -sin(o->latitude * RADIANS) * sin(o->longitude * RADIANS);
  north[1] = cos(o->latitude * RADIANS);
  north[2] = -sin(o->latitude * RADIANS) * cos(o->longitude * RADIANS);
  direction(o->sun_latitude, o->sun_longitude, sun);
  in_view[0] = dot(sun, east);
  in_view[1] = dot(sun, north);
  in_view[2] = dot(sun, forward);

  double radius = (w < h ? w : h) / 2.0 * 0.99 *
                  (o->magnification > 0 ? o->magnification : 1);

  for (int y = 0; y < h; y++)
  {
    unsigned char *p = frame->pixels + (size_t) y * frame->stride;
    for (int x = 0; x < w; x++, p += 3)
    {
      int here = kind[y*w + x];
      double level = 0;
      if (here != SPACE)
      {
        double n[3], lit, shade;
        int coast = 0;
        n[0] = (x + 0.5 - w/2.0) / radius;
        n[1] = (h/2.0 - y - 0.5) / radius;
        n[2] = 1 - n[0]*n[0] - n[1]*n[1];
        n[2] = n[2] > 0 ? sqrt(n[2]) : 0;
        lit = dot(n, in_view);
        shade = 255 * (lit > 0 ? 0.01 + 0.99 * (lit < 1 ? lit : 1) : 0.05);
        for (int dy = -1; dy <= 1 && !coast; dy++)
          for (int dx = -1; dx <= 1; dx++)
          {
            int nx = x + dx, ny = y + dy;
            if (nx >= 0 && nx < w && ny >= 0 && ny < h &&
                kind[ny*w + nx] != SPACE && kind[ny*w + nx] != here)
              coast = 1;
          }
        level = shade * (here == LAND ? 0.42 : 0.13);
        if (coast && level < 85)
          level = 85;
      }
      /* the orange of the clock's Nixie tubes */
      p[0] = (unsigned char) (level * 1.25 * 0.67);
      p[1] = (unsigned char) (level * 0.57 * 0.67);
      p[2] = (unsigned char) (level * 0.16 * 0.67);
    }
  }

  /* A handful of stars that hold still, placed by their own generator so
   * that the renderer's random sequence is left alone. */
  unsigned state = o->star_seed ? o->star_seed : 1;
  for (int placed = 0, tried = 0; o->stars && placed < STARS && tried < 1000; tried++)
  {
    state = state * 1103515245u + 12345u;
    int x = (int) ((state >> 8) % (unsigned) w);
    state = state * 1103515245u + 12345u;
    int y = (int) ((state >> 8) % (unsigned) h);
    if (kind[y*w + x] != SPACE)
      continue;
    unsigned char *p = frame->pixels + (size_t) y * frame->stride + 3*x;
    p[0] = 75;
    p[1] = 34;
    p[2] = 10;
    placed++;
  }
  free(kind);
  return 1;
}
