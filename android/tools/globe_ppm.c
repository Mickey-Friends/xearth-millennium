/* Writes one globe as PPM, for make_art.py: the artwork is the renderer's own. */
#include "xearth_render.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

int main(int argc, char **argv)
{
  XEarthOptions o = xearth_options();
  XEarthFrame frame = {0};
  int flat;

  if (argc != 3) return 2;
  o.width = o.height = atoi(argv[1]);
  flat = !strcmp(argv[2], "flat");   /* evenly lit, to cut the glyph from */
  o.markers = 0;
  o.stars = !flat;
  o.star_seed = 1990;
  o.time = 1;                        /* the sun is fixed below */
  o.fixed_view = o.fixed_sun = 1;
  o.latitude = 20;
  o.longitude = -80;
  o.sun_latitude = flat ? 20 : -15;
  o.sun_longitude = flat ? -80 : -40;
  if (!xearth_render_frame(&o, &frame)) return 1;
  printf("P6\n%d %d\n255\n", frame.width, frame.height);
  fwrite(frame.pixels, 1, frame.stride * frame.height, stdout);
  xearth_frame_free(&frame);
  return 0;
}
