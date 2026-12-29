/*
 * overlay.c
 * kirk johnson
 * july 1993
 *
 * Copyright (C) 1989, 1990, 1993-1995, 1999 Kirk Lauritz Johnson
 *
 * Parts of the source code (as marked) are:
 *   Copyright (C) 1989, 1990, 1991 by Jim Frost
 *   Copyright (C) 1992 by Jamie Zawinski <jwz@lucid.com>
 *
 * Permission to use, copy, modify and freely distribute xearth for
 * non-commercial and not-for-profit purposes is hereby granted
 * without fee, provided that both the above copyright notice and this
 * permission notice appear in all copies and in supporting
 * documentation.
 *
 * Unisys Corporation holds worldwide patent rights on the Lempel Zev
 * Welch (LZW) compression technique employed in the CompuServe GIF
 * image file format as well as in other formats. Unisys has made it
 * clear, however, that it does not require licensing or fees to be
 * paid for freely distributed, non-commercial applications (such as
 * xearth) that employ LZW/GIF technology. Those wishing further
 * information about licensing the LZW patent should contact Unisys
 * directly at (lzw_info@unisys.com) or by writing to
 *
 *   Unisys Corporation
 *   Welch Licensing Department
 *   M/S-C1SW19
 *   P.O. Box 500
 *   Blue Bell, PA 19424
 *
 * The author makes no representations about the suitability of this
 * software for any purpose. It is provided "as is" without express or
 * implied warranty.
 *
 * THE AUTHOR DISCLAIMS ALL WARRANTIES WITH REGARD TO THIS SOFTWARE,
 * INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS,
 * IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY SPECIAL, INDIRECT
 * OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM
 * LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT,
 * NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN
 * CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
 */

#include "xearth.h"
#include "overlay.h"

static void outlined(const OverlayPainter *p, OverlayInk ink,
                     int x, int y, const char *text)
{
  p->text(p->context, OVERLAY_BLACK, x+1, y, text);
  p->text(p->context, OVERLAY_BLACK, x-1, y, text);
  p->text(p->context, OVERLAY_BLACK, x, y+1, text);
  p->text(p->context, OVERLAY_BLACK, x, y-1, text);
  p->text(p->context, ink, x, y, text);
}

static void label_line(const OverlayPainter *p, const char *text,
                       int x, int y, int align)
{
  TextBounds bounds = p->measure(p->context, text);
  x = align & LABEL_LEFT_FLUSH ? x - bounds.left : wdth + x - bounds.right;
  outlined(p, OVERLAY_WHITE, x, y, text);
}

static void draw_label(const OverlayPainter *p, int x, int y, int align)
{
  char buf[128];
  int dy = p->ascent + p->descent + 1;
  y = align & LABEL_TOP_FLUSH ? y + p->ascent : hght + y - p->descent - 2*dy;

  struct tm *local = localtime(&current_time);
  if (!local || !strftime(buf, sizeof(buf), "%d %b %y %H:%M %Z", local))
    buf[0] = '\0';
  label_line(p, buf, x, y, align);

  snprintf(buf, sizeof(buf), "view %.1f %c %.1f %c",
           fabs(view_lat), view_lat < 0 ? 'S' : 'N',
           fabs(view_lon), view_lon < 0 ? 'W' : 'E');
  label_line(p, buf, x, y + dy, align);

  snprintf(buf, sizeof(buf), "sun %.1f %c %.1f %c",
           fabs(sun_lat), sun_lat < 0 ? 'S' : 'N',
           fabs(sun_lon), sun_lon < 0 ? 'W' : 'E');
  label_line(p, buf, x, y + 2*dy, align);
}

static void mark_location(const OverlayPainter *p, const MarkerInfo *info)
{
  int x, y;
  double lat, lon, pos[3];

  lat = info->lat * (M_PI/180);
  lon = info->lon * (M_PI/180);

  pos[0] = sin(lon) * cos(lat);
  pos[1] = sin(lat);
  pos[2] = cos(lon) * cos(lat);

  XFORM_ROTATE(pos, view_pos_info);

  if (proj_type == ProjTypeOrthographic)
  {
    /* if the marker isn't visible, return immediately
     */
    if (pos[2] <= 0) return;
  }
  else if (proj_type == ProjTypeMercator)
  {
    /* apply mercator projection
     */
    pos[0] = MERCATOR_X(pos[0], pos[2]);
    pos[1] = MERCATOR_Y(pos[1]);
  }
  else /* (proj_type == ProjTypeCylindrical) */
  {
    /* apply cylindrical projection
     */
    pos[0] = CYLINDRICAL_X(pos[0], pos[2]);
    pos[1] = CYLINDRICAL_Y(pos[1]);
  }

  const double px = XPROJECT(pos[0]), py = YPROJECT(pos[1]);
  /* The original X protocol carries signed 16-bit drawing coordinates.
   * Reject projections far outside that range before converting to int. */
  if (px < -30000 || px > 30000 || py < -30000 || py > 30000 ||
      !isfinite(px) || !isfinite(py)) return;
  x = (int)px;
  y = (int)py;

  p->ring(p->context, OVERLAY_BLACK, x, y, 3);
  p->ring(p->context, OVERLAY_BLACK, x, y, 1);
  p->ring(p->context, OVERLAY_HIGHLIGHT, x, y, 2);
  if (*info->label)
  {
    TextBounds bounds = p->measure(p->context, info->label);
    switch (info->align)
    {
    case MarkerAlignLeft:
      x -= (bounds.right + 4);
      y += (p->ascent + p->descent) / 3;
      break;

    case MarkerAlignRight:
    case MarkerAlignDefault:
      x += (bounds.left + 3);
      y += (p->ascent + p->descent) / 3;
      break;

    case MarkerAlignAbove:
      x -= (bounds.right - bounds.left) / 2;
      y -= (bounds.descent + 4);
      break;

    case MarkerAlignBelow:
      x -= (bounds.right - bounds.left) / 2;
      y += (bounds.ascent + 5);
      break;

    default:
      assert(0);
    }

    outlined(p, OVERLAY_HIGHLIGHT, x, y, info->label);
  }
}

const XEarthMarker *xearth_extra_markers;
int xearth_extra_marker_count;

/* A caller's marker that repeats one already listed would print twice. */
static int already_marked(const XEarthMarker *extra)
{
  for (const MarkerInfo *m = marker_info; m->label; ++m)
    if (!strcmp(m->label, extra->label) &&
        fabs(m->lat - extra->latitude) < 1 && fabs(m->lon - extra->longitude) < 1)
      return 1;
  return 0;
}

void xearth_overlays(const OverlayPainter *p, int x, int y, int align)
{
  if (do_markers)
  {
    load_marker_info(markerfile ? markerfile : "built-in");
    for (const MarkerInfo *m = marker_info; m->label; ++m)
      mark_location(p, m);
    for (int i = 0; i < xearth_extra_marker_count; ++i)
    {
      const XEarthMarker *extra = &xearth_extra_markers[i];
      MarkerInfo m = { (float) extra->latitude, (float) extra->longitude,
                       (char *) extra->label, MarkerAlignDefault };
      if (!already_marked(extra)) mark_location(p, &m);
    }
  }
  if (do_label) draw_label(p, x, y, align);
}
