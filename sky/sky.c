#include "sky.h"
#include <math.h>
#include <stdlib.h>

#define PI 3.14159265358979323846
#define RADIANS (PI / 180)

double xearth_sidereal(time_t time)
{
  double days = (double) time / 86400 + 2440587.5 - 2451545.0;
  return fmod(280.46061837 + 360.98564736629 * days, 360) * RADIANS;
}

/* Right, up and toward-the-viewer for a view from over (latitude, longitude),
 * in a frame turned so that `turn` is the Greenwich meridian. */
static void axes(const XEarthView *view, double turn,
                 double right[3], double up[3], double out[3])
{
  double lat = view->latitude * RADIANS;
  double lon = view->longitude * RADIANS + turn;
  right[0] = -sin(lon);
  right[1] = cos(lon);
  right[2] = 0;
  up[0] = -sin(lat) * cos(lon);
  up[1] = -sin(lat) * sin(lon);
  up[2] = cos(lat);
  out[0] = cos(lat) * cos(lon);
  out[1] = cos(lat) * sin(lon);
  out[2] = sin(lat);
}

static double dot3(const double a[3], const double b[3])
{
  return a[0]*b[0] + a[1]*b[1] + a[2]*b[2];
}

/* The globe's radius in pixels, as the renderer has it. */
static double globe(const XEarthFrame *frame, const XEarthView *view)
{
  int side = frame->width < frame->height ? frame->width : frame->height;
  return side / 2.0 * 0.99 *
         (view->magnification > 0 ? view->magnification : 1);
}

/* Brightens one pixel toward color; never darkens what is there. */
static void light(XEarthFrame *frame, int x, int y, const double color[3],
                  double level)
{
  if (x < 0 || y < 0 || x >= frame->width || y >= frame->height)
    return;
  unsigned char *p = frame->pixels + (size_t) y * frame->stride + 3 * x;
  for (int i = 0; i < 3; i++)
  {
    int v = (int) (color[i] * level);
    if (v > p[i])
      p[i] = (unsigned char) (v > 255 ? 255 : v);
  }
}

static void block(XEarthFrame *frame, int x, int y, int size,
                  const double color[3], double level)
{
  for (int j = 0; j < size; j++)
    for (int i = 0; i < size; i++)
      light(frame, x + i, y + j, color, level);
}

/* B-V color index to the color the eye would give it. */
static void starlight(double ci, double color[3])
{
  static const struct { double ci, r, g, b; } SCALE[] = {
    { -0.3, 160, 188, 255 }, { 0.0, 205, 220, 255 }, { 0.4, 248, 248, 255 },
    { 0.7, 255, 242, 225 }, { 1.1, 255, 220, 175 }, { 1.7, 255, 188, 130 }
  };
  int i = 1;
  while (i < 5 && ci > SCALE[i].ci)
    i++;
  double f = (ci - SCALE[i-1].ci) / (SCALE[i].ci - SCALE[i-1].ci);
  f = f < 0 ? 0 : f > 1 ? 1 : f;
  color[0] = SCALE[i-1].r + f * (SCALE[i].r - SCALE[i-1].r);
  color[1] = SCALE[i-1].g + f * (SCALE[i].g - SCALE[i-1].g);
  color[2] = SCALE[i-1].b + f * (SCALE[i].b - SCALE[i-1].b);
}

void xearth_sky_stars(XEarthFrame *frame, const XEarthView *view,
                      const unsigned char *tint, int dot)
{
  double right[3], up[3], out[3];
  int w = frame->width, h = frame->height;
  int side = w < h ? w : h;
  /* stereographic: 40 degrees from the middle to the nearest edge */
  double scale = side / 2.0 / (2 * tan(20 * RADIANS));
  double hidden = globe(frame, view) + 1.5 * dot;

  /* stars are fixed in the sky, which the Earth turns under */
  axes(view, xearth_sidereal(view->time), right, up, out);
  for (int n = 0; n < xearth_star_count; n++)
  {
    const XEarthStar *star = &xearth_stars[n];
    double ra = star->ra / 100.0 * RADIANS, dec = star->dec / 100.0 * RADIANS;
    double s[3] = { cos(dec) * cos(ra), cos(dec) * sin(ra), sin(dec) };
    double ahead = -dot3(s, out);           /* we look past the Earth */
    if (ahead < -0.5)
      continue;
    double k = 2 / (1 + ahead) * scale;
    double px = w / 2.0 + k * dot3(s, right), py = h / 2.0 - k * dot3(s, up);
    if (px < -2*dot || py < -2*dot || px > w + 2*dot || py > h + 2*dot)
      continue;
    if (hypot(px - w / 2.0, py - h / 2.0) < hidden)
      continue;

    double mag = star->mag / 100.0, color[3];
    double bright = (6.0 - mag) / 7.4;
    bright = bright < 0 ? 0 : bright > 1 ? 1 : bright;
    double level = 0.36 + 0.64 * pow(bright, 1.1);
    if (tint)
      for (int i = 0; i < 3; i++)
        color[i] = tint[i];
    else
      starlight(star->ci / 100.0, color);
    int size = mag < 1.2 ? 3 * dot : mag < 3.2 ? 2 * dot : dot;
    int x = (int) floor(px - size / 2.0 + 0.5);
    int y = (int) floor(py - size / 2.0 + 0.5);
    block(frame, x, y, size, color, level);
    if (mag < 0.6)                          /* the handful that blaze */
    {
      block(frame, x - dot, y, dot, color, 0.4);
      block(frame, x + size, y, dot, color, 0.4);
      block(frame, x, y - dot, dot, color, 0.4);
      block(frame, x, y + size, dot, color, 0.4);
    }
  }
}

/* Just the letters the two space stations need, 5 wide and 7 high. */
static void word(XEarthFrame *frame, int x, int y, const char *text,
                 const double color[3], int dot)
{
  static const unsigned char I[7] = { 14, 4, 4, 4, 4, 4, 14 };
  static const unsigned char S[7] = { 15, 16, 16, 14, 1, 1, 30 };
  static const unsigned char C[7] = { 14, 17, 16, 16, 16, 17, 14 };
  for (; *text; text++, x += 6 * dot)
  {
    const unsigned char *rows = *text == 'I' ? I : *text == 'S' ? S : C;
    for (int j = 0; j < 7; j++)
      for (int i = 0; i < 5; i++)
        if (rows[j] & (16 >> i))
          block(frame, x + i * dot, y + j * dot, dot, color, 1);
  }
}

int xearth_sky_satellites(XEarthFrame *frame, const XEarthView *view,
                          const XEarthElements *elements, int count,
                          const unsigned char *tint, int dot,
                          XEarthMark *marks)
{
  int shown = 0;
  double right[3], up[3], out[3];
  double color[3] = { 255, 240, 150 };
  double radius = globe(frame, view);
  /* positions come out against the stars; turn the view to match */
  axes(view, xearth_sidereal(view->time), right, up, out);
  if (tint)
    for (int i = 0; i < 3; i++)
      color[i] = tint[i];

  for (int n = 0; n < count; n++)
  {
    double p[3];
    /* two weeks on, an orbit this low is a guess: leave it out */
    if (fabs((double) view->time - elements[n].epoch) > 14 * 86400 ||
        !xearth_sgp4(&elements[n], (double) view->time, p))
      continue;
    double px = dot3(p, right), py = dot3(p, up);
    if (dot3(p, out) < 0 && hypot(px, py) < 1)
      continue;                             /* behind the Earth */
    int x = (int) floor(frame->width / 2.0 + px * radius);
    int y = (int) floor(frame->height / 2.0 - py * radius);
    const char *name = elements[n].number == 25544 ? "ISS" :
                       elements[n].number == 48274 ? "CSS" : NULL;
    int arm = name ? 2 : 1;
    if (marks)
      marks[shown] = (XEarthMark) { x, y, arm, elements[n].number };
    else
      for (int i = -arm; i <= arm; i++)
      {
        block(frame, x + i * dot, y, dot, color, 1);
        block(frame, x, y + i * dot, dot, color, 1);
      }
    shown++;
    if (name)
      word(frame, x + 4 * dot, y - 3 * dot, name, color, dot);
  }
  return shown;
}

void xearth_sky_swarm(XEarthFrame *frame, const XEarthView *view,
                      const float *positions, int count,
                      const unsigned char *tint, int dot)
{
  double right[3], up[3], out[3];
  double color[3] = { 170, 145, 235 };
  double radius = globe(frame, view);
  int size = dot > 1 ? dot - 1 : 1;
  axes(view, xearth_sidereal(view->time), right, up, out);
  if (tint)
    for (int i = 0; i < 3; i++)
      color[i] = tint[i];

  for (int n = 0; n < count; n++)
  {
    double p[3] = { positions[3*n], positions[3*n+1], positions[3*n+2] };
    if (p[0] == 0 && p[1] == 0 && p[2] == 0)
      continue;
    double px = dot3(p, right), py = dot3(p, up);
    if (dot3(p, out) < 0 && hypot(px, py) < 1)
      continue;
    block(frame, (int) floor(frame->width / 2.0 + px * radius),
          (int) floor(frame->height / 2.0 - py * radius), size, color, 0.5);
  }
}

int xearth_plane_at(const XEarthPlane *plane, double t,
                    double *latitude, double *longitude, double *track)
{
  double age = t - plane->time;
  if (age > 25 * 60 || age < -60)
    return 0;
  double d = plane->speed * (age > 0 ? age : 0) / 6371000.0;
  double lat = plane->latitude * RADIANS, lon = plane->longitude * RADIANS;
  double course = plane->track * RADIANS;
  double z = sin(lat) * cos(d) + cos(lat) * sin(d) * cos(course);
  double to = asin(z > 1 ? 1 : z < -1 ? -1 : z);
  double turned = atan2(sin(course) * sin(d) * cos(lat),
                        cos(d) - sin(lat) * z);
  *latitude = to / RADIANS;
  *longitude = remainder((lon + turned) / RADIANS, 360);
  /* the heading drifts along a great circle: take it from the far end */
  *track = d > 1e-9 ?
    fmod(atan2(sin(turned) * cos(lat),
               -cos(to) * sin(lat) + sin(to) * cos(lat) * cos(turned))
         / RADIANS + 360, 360) : plane->track;
  return 1;
}

/* Satellites are gold crosses and stars are dots; planes are small pale blue
 * strokes, bright at the nose and fading astern, lying along their course. */
void xearth_sky_planes(XEarthFrame *frame, const XEarthView *view,
                       const XEarthPlane *planes, int count,
                       const unsigned char *tint, int dot)
{
  double right[3], up[3], out[3];
  double color[3] = { 150, 235, 255 };
  double radius = globe(frame, view);
  axes(view, 0, right, up, out);              /* fixed to the ground */
  if (tint)
    for (int i = 0; i < 3; i++)
      color[i] = tint[i];

  for (int n = 0; n < count; n++)
  {
    double lat, lon, track;
    if (!xearth_plane_at(&planes[n], (double) view->time, &lat, &lon, &track))
      continue;
    lat *= RADIANS;
    lon *= RADIANS;
    track *= RADIANS;
    double p[3] = { cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat) };
    if (dot3(p, out) < 0.02)
      continue;                               /* over the horizon */
    double north[3] = { -sin(lat) * cos(lon), -sin(lat) * sin(lon), cos(lat) };
    double east[3] = { -sin(lon), cos(lon), 0 };
    double ahead[3];
    for (int i = 0; i < 3; i++)
      ahead[i] = north[i] * cos(track) + east[i] * sin(track);
    double dx = dot3(ahead, right), dy = -dot3(ahead, up);
    double length = hypot(dx, dy);
    if (length < 1e-6)
      continue;
    dx /= length;
    dy /= length;
    double px = frame->width / 2.0 + dot3(p, right) * radius;
    double py = frame->height / 2.0 - dot3(p, up) * radius;
    static const double FADE[] = { 0.85, 0.6, 0.4, 0.22 };
    for (int i = 0; i < 4; i++)
      block(frame, (int) floor(px - i * dx * dot - dot / 2.0 + 0.5),
            (int) floor(py - i * dy * dot - dot / 2.0 + 0.5), dot,
            color, FADE[i]);
  }
}
