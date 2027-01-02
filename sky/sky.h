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

/* Where one satellite fell in the frame. arm is how far its cross reaches. */
typedef struct {
  int x, y, arm, number;
  int altitude;             /* kilometres above the ground */
  int lit;                  /* whether the Sun is on it */
} XEarthMark;

/* Draws the satellites over the frame; those behind the globe are hidden.
 * Given marks (room for count of them) the crosses are not drawn but listed
 * there, for the caller to draw and keep moving; only the names are painted.
 * Returns how many are in view. */
int xearth_sky_satellites(XEarthFrame *frame, const XEarthView *view,
                          const XEarthElements *elements, int count,
                          const unsigned char *tint, int dot,
                          XEarthMark *marks);

/* A whole constellation (Starlink) as tiny dim dots under everything else.
 * positions holds three numbers a satellite, as xearth_sgp4 gives them; one
 * with a zero position is skipped. They move slowly enough on screen that the
 * caller can keep them for some seconds. */
void xearth_sky_swarm(XEarthFrame *frame, const XEarthView *view,
                      const float *positions, int count,
                      const unsigned char *tint, int dot);

/* One aircraft as last heard: where, which way (degrees from north), how fast
 * over the ground (m/s) and when (Unix seconds). */
typedef struct {
  double latitude, longitude, track, speed, time;
} XEarthPlane;

/* Moves a plane along its great circle to time t. Returns 0 once the report
 * is more than 25 minutes old. */
int xearth_plane_at(const XEarthPlane *plane, double t,
                    double *latitude, double *longitude, double *track);

/* Short strokes pointing the way each plane is heading. */
void xearth_sky_planes(XEarthFrame *frame, const XEarthView *view,
                       const XEarthPlane *planes, int count,
                       const unsigned char *tint, int dot);

/* Things on the ground. size is a quake's magnitude; flag marks a quake less
 * than an hour old, or where a storm is now (others are its track). */
typedef struct {
  float latitude, longitude, size, flag;
} XEarthItem;

enum { XEARTH_QUAKES, XEARTH_STORMS, XEARTH_FIRES, XEARTH_SHIPS,
       XEARTH_TRAINS, XEARTH_KINDS };

/* One kind of thing, each with its own shape, so that they can be told apart
 * in the one-color looks too. */
void xearth_sky_items(XEarthFrame *frame, const XEarthView *view, int kind,
                      const XEarthItem *items, int count,
                      const unsigned char *tint, int dot);

enum { XEARTH_SUN, XEARTH_MOON, XEARTH_MERCURY, XEARTH_VENUS, XEARTH_MARS,
       XEARTH_JUPITER, XEARTH_SATURN, XEARTH_BODIES };

/* Where on Earth each body is straight overhead: latitude and longitude,
 * good to a fraction of a degree. */
void xearth_bodies(time_t time, double overhead[XEARTH_BODIES][2]);

/* Marks those places. */
void xearth_sky_bodies(XEarthFrame *frame, const XEarthView *view,
                       const unsigned char *tint, int dot);

#endif
