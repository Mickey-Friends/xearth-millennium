/* SGP4 against the python-sgp4 reference (WGS-72), and the sky painter. */
#include "sky.h"
#include <assert.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static const struct { XEarthElements el; double minutes, km[3]; } CASES[] = {
  { { 1798761600.0, 15.50086949, 0.0004, 51.63, 100.0, 80.0, 280.0, 0.00012, 1 }, 0,
    { -1169.469642, 6693.484498, -13.389564 } },
  { { 1798761600.0, 15.50086949, 0.0004, 51.63, 100.0, 80.0, 280.0, 0.00012, 1 }, 97,
    { -2243.165192, 6240.874250, 1468.433645 } },
  { { 1798761600.0, 15.50086949, 0.0004, 51.63, 100.0, 80.0, 280.0, 0.00012, 1 }, 1440,
    { 901.719547, -6724.959548, -387.745102 } },
  { { 1798761600.0, 14.13010524, 0.05439668, 30.356, 333.1774, 182.012, 177.8258, 8.1431259e-05, 1 }, 0,
    { 6798.823973, -3437.689463, 0.005413 } },
  { { 1798761600.0, 14.13010524, 0.05439668, 30.356, 333.1774, 182.012, 177.8258, 8.1431259e-05, 1 }, 2880,
    { 2242.757911, 5900.851646, 3529.468160 } },
  { { 1798761600.0, 14.13010524, 0.05439668, 30.356, 333.1774, 182.012, 177.8258, 8.1431259e-05, 1 }, -1440,
    { 2533.604954, -6406.447886, -2958.340951 } },
  { { 1798761600.0, 16.2, 0.002, 97.4, 10, 20, 30, 0.0002, 1 }, 0,
    { 4276.004190, 93.698569, 5002.811937 } },
  { { 1798761600.0, 16.2, 0.002, 97.4, 10, 20, 30, 0.0002, 1 }, 300,
    { -6500.880613, -1107.516486, -503.647298 } },
  { { 1798761600.0, 16.2, 0.002, 97.4, 10, 20, 30, 0.0002, 1 }, 600,
    { 4736.987886, 1451.494703, -4355.851184 } },
};

int main(void)
{
  for (size_t i = 0; i < sizeof CASES / sizeof *CASES; i++)
  {
    double p[3];
    assert(xearth_sgp4(&CASES[i].el,
                       CASES[i].el.epoch + CASES[i].minutes * 60, p));
    for (int k = 0; k < 3; k++)
      assert(fabs(p[k] * 6378.135 - CASES[i].km[k]) < 0.001);
  }

  /* Looking from over the south pole we face the northern sky: Polaris
   * (magnitude 2) is straight behind the Earth, and other stars show round
   * it. (A globe shrunk to nothing leaves the middle open.) Zooming must
   * not move them. */
  XEarthFrame frame = { 400, 400, 1200, calloc(400, 1200) };
  XEarthView view = { -90, 0, 0.01, 1798761600 };
  assert(frame.pixels && xearth_star_count > 5000);
  xearth_sky_stars(&frame, &view, NULL, 1);
  int lit = 0, middle = 0;
  for (int y = 0; y < 400; y++)
    for (int x = 0; x < 400; x++)
      if (frame.pixels[y * 1200 + 3 * x + 2])
      {
        lit++;
        if (hypot(x - 200, y - 200) < 6 && frame.pixels[y*1200 + 3*x] > 80)
          middle = 1;
      }
  assert(lit > 100 && middle);
  view.magnification = 1;
  memset(frame.pixels, 0, 400 * 1200);
  xearth_sky_stars(&frame, &view, NULL, 1);
  assert(!frame.pixels[200 * 1200 + 600]);     /* the globe is in the way */
  free(frame.pixels);
  /* 300 m/s due east along the equator for 10 minutes is 1.6188 degrees;
   * across the date line it wraps; a stale report is dropped. */
  XEarthPlane plane = { 0, 179.5, 90, 300, 1000 };
  double lat, lon, track;
  assert(xearth_plane_at(&plane, 1600, &lat, &lon, &track));
  assert(fabs(lat) < 1e-6 && fabs(track - 90) < 1e-6 &&
         fabs(lon - (179.5 + 1.61880 - 360)) < 1e-4);
  assert(!xearth_plane_at(&plane, 1000 + 1501, &lat, &lon, &track));
  /* one of a swarm: in front it shows, dimly; behind the globe it doesn't */
  XEarthFrame small = { 100, 100, 300, calloc(100, 300) };
  XEarthView over = { 0, 0, 1, 1798761600 };
  double turn = xearth_sidereal(over.time);
  float at[3] = { (float) (1.08 * cos(turn)), (float) (1.08 * sin(turn)), 0 };
  xearth_sky_swarm(&small, &over, at, 1, NULL, 1);
  int brightest = 0, count = 0;
  for (size_t i = 2; i < 100 * 300; i += 3)
    if (small.pixels[i])
    {
      count++;
      brightest = small.pixels[i];
    }
  assert(count == 1 && brightest > 80 && brightest < 140);
  memset(small.pixels, 0, 100 * 300);
  at[0] = -at[0];
  at[1] = -at[1];
  xearth_sky_swarm(&small, &over, at, 1, NULL, 1);
  for (size_t i = 0; i < 100 * 300; i++)
    assert(!small.pixels[i]);
  free(small.pixels);
  /* a quake facing us is a ring round its place; one behind is not drawn */
  XEarthFrame disc = { 100, 100, 300, calloc(100, 300) };
  XEarthView face = { 0, 0, 1, 1798761600 };
  XEarthItem quake = { 0, 0, 5, 0 };
  xearth_sky_items(&disc, &face, XEARTH_QUAKES, &quake, 1, NULL, 1);
  assert(disc.pixels[50 * 300 + 3 * (50 + 6)] > 200);
  assert(!disc.pixels[50 * 300 + 150]);
  memset(disc.pixels, 0, 100 * 300);
  quake.longitude = 180;
  xearth_sky_items(&disc, &face, XEARTH_QUAKES, &quake, 1, NULL, 1);
  for (size_t i = 0; i < 100 * 300; i++)
    assert(!disc.pixels[i]);
  free(disc.pixels);

  /* 2027-01-01 00:00 UTC against PyEphem (apparent, equator of date) */
  double overhead[XEARTH_BODIES][2];
  xearth_bodies(1798761600, overhead);
  static const double WANT[XEARTH_BODIES][2] = {
    { -23.036, -179.199 }, { -13.825, 100.633 }, { -24.782, -179.511 }, { -15.367, 131.555 }, { 10.897, 62.245 }, { 13.576, 48.575 }, { 1.047, -91.803 } };
  for (int n = 0; n < XEARTH_BODIES; n++)
    assert(fabs(overhead[n][0] - WANT[n][0]) < 0.6 &&
           fabs(remainder(overhead[n][1] - WANT[n][1], 360)) < 0.6);
  puts("sky: ok");
  return 0;
}
