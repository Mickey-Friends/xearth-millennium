#include "sky.h"
#include <math.h>
#include <stdlib.h>
#include <string.h>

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

/* Just the letters the stations and planets need, 5 wide and 7 high. */
static void word(XEarthFrame *frame, int x, int y, const char *text,
                 const double color[3], int dot)
{
  static const char HAVE[] = "ACEIJMNPRSTUV";
  static const unsigned char GLYPHS[][7] = {
    { 14, 17, 17, 31, 17, 17, 17 },     /* A */
    { 14, 17, 16, 16, 16, 17, 14 },     /* C */
    { 31, 16, 16, 30, 16, 16, 31 },     /* E */
    { 14, 4, 4, 4, 4, 4, 14 },          /* I */
    { 7, 2, 2, 2, 2, 18, 12 },          /* J */
    { 17, 27, 21, 21, 17, 17, 17 },     /* M */
    { 17, 25, 21, 19, 17, 17, 17 },     /* N */
    { 30, 17, 17, 30, 16, 16, 16 },     /* P */
    { 30, 17, 17, 30, 20, 18, 17 },     /* R */
    { 15, 16, 16, 14, 1, 1, 30 },       /* S */
    { 31, 4, 4, 4, 4, 4, 4 },           /* T */
    { 17, 17, 17, 17, 17, 17, 14 },     /* U */
    { 17, 17, 17, 17, 17, 10, 4 }       /* V */
  };
  for (; *text; text++, x += 6 * dot)
  {
    const char *at = strchr(HAVE, *text);
    if (!at)
      continue;
    const unsigned char *rows = GLYPHS[at - HAVE];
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
  double overhead[XEARTH_BODIES][2], sun[3];
  xearth_bodies(view->time, overhead);
  double lat = overhead[XEARTH_SUN][0] * RADIANS;
  double ra = overhead[XEARTH_SUN][1] * RADIANS + xearth_sidereal(view->time);
  sun[0] = cos(lat) * cos(ra);
  sun[1] = cos(lat) * sin(ra);
  sun[2] = sin(lat);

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
    {
      /* in the Earth's shadow: behind it from the Sun and inside its width */
      double along = dot3(p, sun), off = dot3(p, p) - along * along;
      marks[shown] = (XEarthMark) { x, y, arm, elements[n].number,
        (int) ((sqrt(dot3(p, p)) - 1) * 6378), !(along < 0 && off < 1) };
    }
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

/* Where a place falls in the frame; 0 if it is round the back. */
static int ground(const XEarthFrame *frame, const XEarthView *view,
                  double latitude, double longitude, int *x, int *y)
{
  double right[3], up[3], out[3];
  double lat = latitude * RADIANS, lon = longitude * RADIANS;
  double p[3] = { cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat) };
  axes(view, 0, right, up, out);
  if (dot3(p, out) < 0.02)
    return 0;
  *x = (int) floor(frame->width / 2.0 + dot3(p, right) * globe(frame, view));
  *y = (int) floor(frame->height / 2.0 - dot3(p, up) * globe(frame, view));
  return 1;
}

/* One grain at (i, j) grains from (x, y). */
static void grain(XEarthFrame *frame, int x, int y, int i, int j, int dot,
                  const double color[3], double level)
{
  block(frame, x + i * dot, y + j * dot, dot, color, level);
}

static void ring(XEarthFrame *frame, int x, int y, double radius, int dot,
                 const double color[3], double level)
{
  int steps = (int) (radius * 7) + 8;
  for (int n = 0; n < steps; n++)
  {
    double a = 2 * PI * n / steps;
    grain(frame, x, y, (int) lround(radius * cos(a)),
          (int) lround(radius * sin(a)), dot, color, level);
  }
}

void xearth_sky_items(XEarthFrame *frame, const XEarthView *view, int kind,
                      const XEarthItem *items, int count,
                      const unsigned char *tint, int dot)
{
  static const double COLORS[XEARTH_KINDS][3] = {
    { 255, 80, 220 },       /* quakes: magenta rings */
    { 255, 255, 255 },      /* storms: white whirls */
    { 255, 130, 20 },       /* fires: orange flames */
    { 0, 240, 200 },        /* ships: teal boxes */
    { 255, 170, 215 }       /* trains: pink double bars */
  };
  double color[3];
  if (kind < 0 || kind >= XEARTH_KINDS)
    return;
  for (int i = 0; i < 3; i++)
    color[i] = tint ? tint[i] : COLORS[kind][i];

  for (int n = 0; n < count; n++)
  {
    int x, y;
    if (!ground(frame, view, items[n].latitude, items[n].longitude, &x, &y))
      continue;
    switch (kind)
    {
    case XEARTH_QUAKES:
    {
      double r = 2 + (items[n].size - 2.5) * 1.6;
      ring(frame, x, y, r < 2 ? 2 : r > 11 ? 11 : r, dot, color, 0.9);
      if (items[n].flag > 0)
        grain(frame, x, y, 0, 0, dot, color, 1);
      break;
    }
    case XEARTH_STORMS:
      if (items[n].flag > 0)            /* the hurricane sign */
      {
        ring(frame, x, y, 2.5, dot, color, 1);
        for (int k = 0; k <= 5; k++)
        {
          int along = k, off = 3 + k * k / 8;
          grain(frame, x, y, along, -off, dot, color, 1);
          grain(frame, x, y, -along, off, dot, color, 1);
        }
      }
      else
        grain(frame, x, y, 0, 0, dot, color, 0.6);
      break;
    case XEARTH_FIRES:                  /* a solid triangle */
      for (int j = 0; j < 5; j++)
        for (int i = -j / 2; i <= j / 2; i++)
          grain(frame, x, y, i, j - 3, dot, color, 1);
      break;
    case XEARTH_SHIPS:                  /* a hollow box */
      for (int i = -1; i <= 1; i++)
        for (int j = -1; j <= 1; j++)
          if (i || j)
            grain(frame, x, y, i, j, dot, color, 0.75);
      break;
    case XEARTH_TRAINS:                 /* two short rails */
      for (int i = -2; i <= 2; i++)
      {
        grain(frame, x, y, i, -1, dot, color, 0.85);
        grain(frame, x, y, i, 1, dot, color, 0.85);
      }
      break;
    }
  }
}

static double wrap(double degrees)
{
  return remainder(degrees, 360);
}

/* Ecliptic direction (degrees) to the point on Earth beneath it. */
static void beneath(double lambda, double beta, double obliquity,
                    double sidereal, double out[2])
{
  double l = lambda * RADIANS, b = beta * RADIANS, e = obliquity * RADIANS;
  double x = cos(b) * cos(l);
  double y = cos(e) * cos(b) * sin(l) - sin(e) * sin(b);
  double z = sin(e) * cos(b) * sin(l) + cos(e) * sin(b);
  out[0] = asin(z) / RADIANS;
  out[1] = wrap(atan2(y, x) / RADIANS - sidereal);
}

/* Heliocentric ecliptic position of a planet, J2000, from JPL's approximate
 * elements for 1800 to 2050 (ssd.jpl.nasa.gov/planets/approx_pos.html). */
static void orbit(int which, double t, double p[3])
{
  static const double E[6][12] = {
    /* a, e, I, L, long. of perihelion, long. of node; then per century */
    { 0.38709927, 0.20563593, 7.00497902, 252.25032350, 77.45779628,
      48.33076593, 0.00000037, 0.00001906, -0.00594749, 149472.67411175,
      0.16047689, -0.12534081 },
    { 0.72333566, 0.00677672, 3.39467605, 181.97909950, 131.60246718,
      76.67984255, 0.00000390, -0.00004107, -0.00078890, 58517.81538729,
      0.00268329, -0.27769418 },
    { 1.00000261, 0.01671123, -0.00001531, 100.46457166, 102.93768193, 0,
      0.00000562, -0.00004392, -0.01294668, 35999.37244981, 0.32327364, 0 },
    { 1.52371034, 0.09339410, 1.84969142, -4.55343205, -23.94362959,
      49.55953891, 0.00001847, 0.00007882, -0.00813131, 19140.30268499,
      0.44441088, -0.29257343 },
    { 5.20288700, 0.04838624, 1.30439695, 34.39644051, 14.72847983,
      100.47390909, -0.00011607, -0.00013253, -0.00183714, 3034.74612775,
      0.21252668, 0.20469106 },
    { 9.53667594, 0.05386179, 2.48599187, 49.95424423, 92.59887831,
      113.66242448, -0.00125060, -0.00050991, 0.00193609, 1222.49362201,
      -0.41897216, -0.28867794 }
  };
  double v[6];
  for (int i = 0; i < 6; i++)
    v[i] = E[which][i] + E[which][i + 6] * t;
  double a = v[0], e = v[1], inc = v[2] * RADIANS;
  double node = v[5] * RADIANS, argument = (v[4] - v[5]) * RADIANS;
  double mean = wrap(v[3] - v[4]) * RADIANS, anomaly = mean;
  for (int i = 0; i < 8; i++)
    anomaly -= (anomaly - e * sin(anomaly) - mean) / (1 - e * cos(anomaly));
  double x = a * (cos(anomaly) - e), y = a * sqrt(1 - e * e) * sin(anomaly);
  double c = cos(argument), s = sin(argument);
  double u = c * x - s * y, w = s * x + c * y;
  p[0] = cos(node) * u - sin(node) * cos(inc) * w;
  p[1] = sin(node) * u + cos(node) * cos(inc) * w;
  p[2] = sin(inc) * w;
}

void xearth_bodies(time_t time, double overhead[XEARTH_BODIES][2])
{
  double t = ((double) time / 86400 + 2440587.5 - 2451545.0) / 36525;
  double obliquity = 23.4393 - 0.0130 * t;
  double sidereal = xearth_sidereal(time) / RADIANS;
  double precession = 1.39697 * t;
  double earth[3], p[3];

  orbit(2, t, earth);
  beneath(atan2(-earth[1], -earth[0]) / RADIANS + precession, 0,
          obliquity, sidereal, overhead[XEARTH_SUN]);

#define S(a, b) sin(((a) + (b) * t) * RADIANS)
  /* the Astronomical Almanac's short series for the Moon */
  double lambda = 218.32 + 481267.881 * t + 6.29 * S(135.0, 477198.87)
      - 1.27 * S(259.3, -413335.36) + 0.66 * S(235.7, 890534.22)
      + 0.21 * S(269.9, 954397.74) - 0.19 * S(357.5, 35999.05)
      - 0.11 * S(186.5, 966404.03);
  double beta = 5.13 * S(93.3, 483202.02) + 0.28 * S(228.2, 960400.89)
      - 0.28 * S(318.3, 6003.15) - 0.17 * S(217.6, -407332.21);
#undef S
  beneath(wrap(lambda), beta, obliquity, sidereal, overhead[XEARTH_MOON]);

  static const int ORBIT[] = { 0, 1, 3, 4, 5 };
  for (int n = 0; n < 5; n++)
  {
    orbit(ORBIT[n], t, p);
    double x = p[0] - earth[0], y = p[1] - earth[1], z = p[2] - earth[2];
    beneath(atan2(y, x) / RADIANS + precession,
            atan2(z, hypot(x, y)) / RADIANS, obliquity, sidereal,
            overhead[XEARTH_MERCURY + n]);
  }
}

void xearth_sky_bodies(XEarthFrame *frame, const XEarthView *view,
                       const unsigned char *tint, int dot)
{
  static const double COLORS[XEARTH_BODIES][3] = {
    { 255, 220, 0 }, { 225, 225, 235 }, { 190, 180, 170 }, { 255, 250, 200 },
    { 255, 110, 70 }, { 255, 200, 150 }, { 230, 205, 120 }
  };
  static const char *NAMES[XEARTH_BODIES] =
    { NULL, NULL, "MER", "VEN", "MAR", "JUP", "SAT" };
  double overhead[XEARTH_BODIES][2];
  xearth_bodies(view->time, overhead);

  /* the Sun last, so a planet close to it doesn't paint it out */
  for (int n = XEARTH_BODIES - 1; n >= 0; n--)
  {
    int x, y;
    double color[3];
    if (!ground(frame, view, overhead[n][0], overhead[n][1], &x, &y))
      continue;
    for (int i = 0; i < 3; i++)
      color[i] = tint ? tint[i] : COLORS[n][i];
    if (n == XEARTH_SUN)
    {
      for (int j = -3; j <= 3; j++)
        for (int i = -3; i <= 3; i++)
          if (i * i + j * j <= 10)
            grain(frame, x, y, i, j, dot, color, 1);
      for (int k = 5; k <= 7; k++)
        for (int j = -1; j <= 1; j++)
          for (int i = -1; i <= 1; i++)
            if (i || j)
            {
              int r = i && j ? k * 7 / 10 : k;
              grain(frame, x, y, i * r, j * r, dot, color, 1);
            }
    }
    else if (n == XEARTH_MOON)          /* a crescent, whatever the phase */
    {
      for (int j = -5; j <= 5; j++)
        for (int i = -5; i <= 5; i++)
          if (i * i + j * j <= 27 && (i - 3) * (i - 3) + (j + 1) * (j + 1) > 20)
            grain(frame, x, y, i, j, dot, color, 1);
    }
    else                                /* a named diamond */
    {
      for (int i = -3; i <= 3; i++)
      {
        int j = 3 - abs(i);
        grain(frame, x, y, i, j, dot, color, 1);
        grain(frame, x, y, i, -j, dot, color, 1);
      }
      word(frame, x + 5 * dot, y - 3 * dot, NAMES[n], color, dot);
    }
  }
}
