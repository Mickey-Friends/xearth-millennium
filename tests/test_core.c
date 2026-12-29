#include "xearth_render.h"
#include <assert.h>
#include <string.h>

int main(void)
{
  XEarthOptions options = xearth_options();
  XEarthFrame a = {0}, b = {0};
  options.stars = 0;
  options.width = 320;
  options.height = 240;
  options.time = (time_t)1734782400;
  options.fixed_view = 1;
  options.latitude = 36;
  options.longitude = -103;
  options.label = 1;
  assert(xearth_render_frame(&options, &a));
  assert(xearth_render_frame(&options, &b));
  assert(a.width == 320 && a.height == 240 && a.stride == 960);
  assert(!memcmp(a.pixels, b.pixels, a.stride*a.height));
  options.markers = 0;
  assert(xearth_render_frame(&options, &b));
  assert(memcmp(a.pixels, b.pixels, a.stride*a.height));
  options.markers = 0;
  assert(xearth_render_frame(&options, &a));
  options.magnification = 1.0;            /* 0 and 1 are the same view */
  assert(xearth_render_frame(&options, &b));
  assert(!memcmp(a.pixels, b.pixels, a.stride*a.height));
  options.magnification = 3.0;
  assert(xearth_render_frame(&options, &b));
  assert(memcmp(a.pixels, b.pixels, a.stride*a.height));
  options.magnification = -1;
  assert(!xearth_render_frame(&options, &b));
  options.magnification = 0;
  options.stars = 1;                      /* a fixed seed holds the stars still */
  options.star_seed = 7;
  assert(xearth_render_frame(&options, &a));
  assert(xearth_render_frame(&options, &b));
  assert(!memcmp(a.pixels, b.pixels, a.stride*a.height));
  options.width = 0;
  assert(!xearth_render_frame(&options, &b));
  assert(b.width == 320);
  xearth_frame_free(&a);
  xearth_frame_free(&b);
  assert(!a.pixels && !b.pixels);
  return 0;
}
