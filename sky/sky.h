/* A real sky for xearth: stars where they are, and satellites where they are.
 * Both are painted over a finished orthographic frame, so the original
 * renderer is untouched. Nothing here comes from xearth 1.1. */
#ifndef XEARTH_SKY_H
#define XEARTH_SKY_H

#include "xearth_render.h"

typedef struct {
  unsigned short ra;        /* degrees * 100 */
  short dec, mag, ci;       /* each * 100 */
} XEarthStar;

extern const XEarthStar xearth_stars[];
extern const int xearth_star_count;

/* Where the picture is looking from, and when. */
typedef struct {
  double latitude, longitude;   /* the point under the viewer, degrees */
  double magnification;         /* of the globe; 0 means 1 */
  time_t time;
} XEarthView;

/* Greenwich sidereal angle, radians. */
double xearth_sidereal(time_t time);

/* The stars behind the globe. The sky takes up 80 degrees across the short
 * side whatever the zoom, north up. tint recolors them for the one-color
 * looks (NULL keeps each star's own color); dot is the size of the smallest
 * star in pixels. */
void xearth_sky_stars(XEarthFrame *frame, const XEarthView *view,
                      const unsigned char *tint, int dot);

/* One satellite's orbit, as published (OMM names, degrees, revs a day). */
typedef struct {
  double epoch;             /* Unix seconds */
  double mean_motion, eccentricity, inclination, ascending_node,
         arg_of_perigee, mean_anomaly, bstar;
  int number;               /* NORAD catalog number */
} XEarthElements;

/* SGP4 for low orbits (period under 225 minutes). position is in Earth radii,
 * in the frame the elements are given in (TEME). Returns 0 for an orbit it
 * does not handle or that has decayed. */
int xearth_sgp4(const XEarthElements *elements, double unix_time,
                double position[3]);

/* Draws the satellites over the frame; those behind the globe are hidden. */
void xearth_sky_satellites(XEarthFrame *frame, const XEarthView *view,
                           const XEarthElements *elements, int count,
                           const unsigned char *tint, int dot);

#endif
