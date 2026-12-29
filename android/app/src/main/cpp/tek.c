/* Draws xearth's own coastline polygons as antialiased vectors with a soft
 * glow, straight from the map data, so motion is smooth below a pixel. */
#include "tek.h"
#include <math.h>
#include <stdlib.h>

#define RADIANS (3.14159265358979323846 / 180)
#define MAP_SCALE 30000.0   /* MAP_DATA_SCALE in scan.c */

extern short map_data[];

typedef struct {
  unsigned char *level;
  int w, h;
  double core, reach;       /* half width of the beam, and of its soft edge */
} Tube;

static unsigned char beam(const Tube *t, double d)
{
  if (d <= t->core)
    return 255;
  if (d >= t->reach)
    return 0;
  return (unsigned char) ((t->reach - d) * 255);
}

static void light_pixel(Tube *t, int x, int y, double d)
{
  unsigned char v = beam(t, d);
  if (v > t->level[y*t->w + x])
    t->level[y*t->w + x] = v;
}

/* A short stroke. Long ones are cut up so that each box stays small. */
static void stroke(Tube *t, double x0, double y0, double x1, double y1)
{
  double r = t->reach;
  int left = (int) floor((x0 < x1 ? x0 : x1) - r);
  int right = (int) ceil((x0 > x1 ? x0 : x1) + r);
  int top = (int) floor((y0 < y1 ? y0 : y1) - r);
  int bottom = (int) ceil((y0 > y1 ? y0 : y1) + r);
  double dx = x1 - x0, dy = y1 - y0, square = dx*dx + dy*dy;

  if (left < 0) left = 0;
  if (top < 0) top = 0;
  if (right > t->w - 1) right = t->w - 1;
  if (bottom > t->h - 1) bottom = t->h - 1;
  for (int y = top; y <= bottom; y++)
    for (int x = left; x <= right; x++)
    {
      double px = x + 0.5 - x0, py = y + 0.5 - y0;
      double along = square > 0 ? (px*dx + py*dy) / square : 0;
      if (along < 0) along = 0;
      if (along > 1) along = 1;
      px -= along * dx;
      py -= along * dy;
      double d2 = px*px + py*py;
      if (d2 <= t->core * t->core)
        t->level[y*t->w + x] = 255;
      else if (d2 < r*r)
        light_pixel(t, x, y, sqrt(d2));
    }
}

static void line(Tube *t, double x0, double y0, double x1, double y1)
{
  double r = t->reach;
  if ((x0 < -r && x1 < -r) || (y0 < -r && y1 < -r) ||
      (x0 > t->w + r && x1 > t->w + r) || (y0 > t->h + r && y1 > t->h + r))
    return;
  double length = hypot(x1 - x0, y1 - y0);
  int pieces = 1 + (int) (length / 8);
  if (pieces > 2000)
    pieces = 2000;
  for (int i = 0; i < pieces; i++)
    stroke(t, x0 + (x1 - x0) * i / pieces, y0 + (y1 - y0) * i / pieces,
           x0 + (x1 - x0) * (i + 1) / pieces, y0 + (y1 - y0) * (i + 1) / pieces);
}

/* A running-sum average over `radius` neighbours each side, for `lines` runs
 * of `length` values `step` apart; runs start `next` apart. */
static void box_blur(const float *from, float *to, int lines, int length,
                     int next, int step, int radius)
{
  float share = 1.0f / (2*radius + 1);
  for (int l = 0; l < lines; l++)
  {
    const float *in = from + (size_t) l * next;
    float *out = to + (size_t) l * next;
    float sum = 0;
    for (int i = 0; i < radius && i < length; i++)
      sum += in[i*step];
    for (int i = 0; i < length; i++)
    {
      if (i + radius < length)
        sum += in[(i + radius) * step];
      if (i - radius - 1 >= 0)
        sum -= in[(i - radius - 1) * step];
      out[i*step] = sum > 0 ? sum * share : 0;
    }
  }
}

int xearth_tek_frame(const XEarthOptions *o, XEarthFrame *frame,
                     int amber, double gain)
{
  int w = o->width, h = o->height;
  Tube tube;

  if (!o->fixed_view || w < 1 || h < 1 || w > 4096 || h > 4096)
    return 0;
  xearth_frame_free(frame);
  frame->pixels = malloc((size_t) w * h * 3);
  tube.level = calloc((size_t) w * h, 1);
  if (!frame->pixels || !tube.level)
  {
    free(tube.level);
    xearth_frame_free(frame);
    return 0;
  }
  frame->width = w;
  frame->height = h;
  frame->stride = (size_t) w * 3;
  tube.w = w;
  tube.h = h;
  double size = (w < h ? w : h) / 1080.0;
  tube.core = size > 0.7 ? 0.75 * size : 0.5;
  tube.reach = tube.core + 1;

  double lat = o->latitude * RADIANS, lon = o->longitude * RADIANS;
  double east[3] = { cos(lon), 0, -sin(lon) };
  double north[3] = { -sin(lat)*sin(lon), cos(lat), -sin(lat)*cos(lon) };
  double front[3] = { sin(lon)*cos(lat), sin(lat), cos(lon)*cos(lat) };
  double radius = (w < h ? w : h) / 2.0 * 0.99 *
                  (o->magnification > 0 ? o->magnification : 1);
  double cx = w / 2.0, cy = h / 2.0;

  for (const short *raw = map_data; raw[0] != 0; raw += 2 + 3*raw[0])
  {
    int count = raw[0];
    const short *step = raw + 2;
    long x = 0, y = 0, z = 0;
    double first[3] = {0}, last[3] = {0}, p[3] = {0};

    for (int i = 0; i <= count; i++)
    {
      if (i < count)
      {
        x += step[3*i];
        y += step[3*i + 1];
        z += step[3*i + 2];
        double v[3] = { x / MAP_SCALE, y / MAP_SCALE, z / MAP_SCALE };
        p[0] = v[0]*east[0] + v[1]*east[1] + v[2]*east[2];
        p[1] = v[0]*north[0] + v[1]*north[1] + v[2]*north[2];
        p[2] = v[0]*front[0] + v[1]*front[1] + v[2]*front[2];
      }
      else
        for (int k = 0; k < 3; k++)
          p[k] = first[k];

      if (i == 0)
        for (int k = 0; k < 3; k++)
          first[k] = p[k];
      else if (last[2] > 0 || p[2] > 0)
      {
        double a[3], b[3];
        for (int k = 0; k < 3; k++)
        {
          a[k] = last[k];
          b[k] = p[k];
        }
        if (a[2] <= 0 || b[2] <= 0)
        {
          /* cut the stroke where it goes behind the globe */
          double cut = a[2] / (a[2] - b[2]);
          double *hidden = a[2] <= 0 ? a : b;
          double edge[3];
          for (int k = 0; k < 3; k++)
            edge[k] = a[k] + cut * (b[k] - a[k]);
          for (int k = 0; k < 3; k++)
            hidden[k] = edge[k];
        }
        line(&tube, cx + a[0]*radius, cy - a[1]*radius,
             cx + b[0]*radius, cy - b[1]*radius);
      }
      for (int k = 0; k < 3; k++)
        last[k] = p[k];
    }
  }

  /* the rim */
  double reach = tube.reach;
  for (int y = 0; y < h; y++)
  {
    double dy = y + 0.5 - cy;
    double outer = (radius + reach) * (radius + reach) - dy*dy;
    if (outer <= 0)
      continue;
    double inner = (radius - reach) * (radius - reach) - dy*dy;
    int far = (int) sqrt(outer) + 1;
    int near = inner > 0 ? (int) sqrt(inner) - 1 : 0;
    for (int side = -1; side <= 1; side += 2)
      for (int n = near > 0 ? near : 0; n <= far; n++)
      {
        int x = (int) floor(cx + side * n);
        if (x >= 0 && x < w)
          light_pixel(&tube, x, y, fabs(hypot(x + 0.5 - cx, dy) - radius));
      }
  }

  unsigned char table[256][3];
  const double ground[2][3] = { { 1, 7, 3 }, { 5, 3, 0 } };
  const double phosphor[2][3] = { { 110, 255, 140 }, { 255, 172, 40 } };
  for (int v = 0; v < 256; v++)
    for (int k = 0; k < 3; k++)
    {
      double c = gain * (ground[amber != 0][k] + phosphor[amber != 0][k] * v / 255);
      table[v][k] = (unsigned char) (c > 255 ? 255 : c);
    }
  /* The halo: a quarter-size copy, blurred, and laid back over the lines. */
  int gw = w / 4 + 2, gh = h / 4 + 2;
  int blur = (int) (3 * size + 0.5);
  if (blur < 1)
    blur = 1;
  float *glow = calloc((size_t) gw * gh, sizeof *glow);
  float *pass = calloc((size_t) gw * gh, sizeof *pass);
  if (!glow || !pass)
  {
    free(glow);
    free(pass);
    free(tube.level);
    xearth_frame_free(frame);
    return 0;
  }
  for (int y = 0; y < h; y++)
    for (int x = 0; x < w; x++)
      glow[(y/4)*gw + x/4] += tube.level[y*w + x] / 16.0f;
  for (int round = 0; round < 2; round++)
  {
    box_blur(glow, pass, gh, gw, gw, 1, blur);   /* along rows */
    box_blur(pass, glow, gw, gh, 1, gw, blur);   /* down columns */
  }
  for (int y = 0; y < h; y++)
  {
    double gy = y / 4.0 - 0.375;
    int y0 = gy > 0 ? (int) gy : 0;
    float fy = gy > 0 ? (float) (gy - y0) : 0;
    const float *above = glow + (size_t) y0 * gw, *below = above + gw;
    unsigned char *out = frame->pixels + (size_t) y * frame->stride;
    const unsigned char *lines = tube.level + (size_t) y * w;
    for (int x = 0; x < w; x++, out += 3)
    {
      int gx = x >= 2 ? (x - 2) / 4 : 0;
      float fx = x >= 2 ? ((x - 2) % 4) * 0.25f + 0.125f : 0;
      float top = above[gx] + (above[gx+1] - above[gx]) * fx;
      float low = below[gx] + (below[gx+1] - below[gx]) * fx;
      int v = lines[x] * 7 / 8 + (int) ((top + (low - top) * fy) * 0.55f);
      const unsigned char *c = table[v > 255 ? 255 : v];
      out[0] = c[0];
      out[1] = c[1];
      out[2] = c[2];
    }
  }
  free(glow);
  free(pass);
  free(tube.level);
  return 1;
}
