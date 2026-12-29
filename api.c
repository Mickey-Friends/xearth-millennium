#include "xearth_render.h"
#include "xearth.h"
#include "overlay.h"
#include <stdint.h>

XEarthOptions xearth_options(void)
{
  return (XEarthOptions){
    .width = DefaultWdthHght, .height = DefaultWdthHght,
    .projection = XEARTH_ORTHOGRAPHIC, .stars = 1, .markers = 1, .dither = 1
  };
}

static int position_valid(double lat, double lon)
{
  return lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
}

int xearth_render_frame(const XEarthOptions *o, XEarthFrame *frame)
{
  if (!o || !frame || o->width < 1 || o->width > 16384 ||
      o->height < 1 || o->height > 16384 ||
      (size_t)o->width * o->height > 32u*1024u*1024u ||
      o->projection < XEARTH_ORTHOGRAPHIC || o->projection > XEARTH_CYLINDRICAL ||
      !(o->magnification >= 0 && o->magnification <= 100) ||
      (o->fixed_view && !position_valid(o->latitude, o->longitude)) ||
      (o->fixed_sun && !position_valid(o->sun_latitude, o->sun_longitude)))
    return 0;
  if (o->extra_marker_count < 0 || (o->extra_marker_count && !o->extra_markers))
    return 0;
  for (int i = 0; i < o->extra_marker_count; i++)
    if (!o->extra_markers[i].label ||
        !position_valid(o->extra_markers[i].latitude,
                        o->extra_markers[i].longitude))
      return 0;

  set_defaults();
  wdth = o->width;
  hght = o->height;
  proj_type = o->projection;
  fixed_time = o->time;
  if (o->magnification > 0)
    view_mag = o->magnification;
  if (o->star_seed)
    srandom(o->star_seed);
  if (o->fixed_view)
  {
    view_pos_type = ViewPosTypeFixed;
    view_lat = o->latitude;
    view_lon = o->longitude;
  }
  if (o->fixed_sun)
  {
    compute_sun_pos = 0;
    sun_lat = o->sun_latitude;
    sun_lon = o->sun_longitude;
  }
  do_grid = o->grid;
  do_stars = o->stars;
  do_markers = o->markers;
  do_label = o->label;
  markerfile = o->marker_file;
  xearth_extra_markers = o->extra_markers;
  xearth_extra_marker_count = o->extra_marker_count;
  xearth_frame_render(frame, o->dither);
  xearth_frame_overlays(frame, -5, -5, 0);
  markerfile = NULL;
  xearth_extra_markers = NULL;
  xearth_extra_marker_count = 0;
  return 1;
}
