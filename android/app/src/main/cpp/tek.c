/* Draws xearth's own coastline polygons the way a vector tube's beam would:
 * straight strokes, faint where the beam races along the middle of them and
 * bright where it starts, stops or turns. It can stop part way through the
 * drawing, or show the beam going round a finished one again. */
#include "tek.h"
#include <math.h>
#include <stdlib.h>
#include <string.h>

#define RADIANS (3.14159265358979323846 / 180)
#define MAP_SCALE 30000.0   /* MAP_DATA_SCALE in scan.c */
#define RIM_CHORDS 48

extern short map_data[];

/* The two tubes. */
typedef struct {
  double mid;               /* light left in the middle of a long stroke */
  double dot;               /* size of the hot spot at a sharp corner */
  double tolerance;         /* how far a stroke may cut across the coast */
  double ground[3], phosphor[3], wash[3];
  double hot[3];            /* what the brightest spots run toward */
  double beam;              /* how much fatter than the green tube's */
} Look;

static const Look GREEN = { 0.48, 0.9, 1.3,
  { 1, 7, 5 }, { 90, 250, 190 }, { 8, 26, 20 }, { 172.5, 252.5, 222.5 }, 1.0 };
/* The orange of the clock's Nixie tubes. */
static const Look ORANGE = { 0.40, 1.4, 2.4,
  { 5, 2, 0 }, { 255, 116, 34 }, { 0, 0, 0 }, { 255, 196, 120 }, 1.25 };

typedef struct {
  unsigned char *level;
  int w, h;
  double size;              /* 1 for a screen 1080 pixels across */
  double core;              /* half width of the beam */
} Tube;

/* One straight move of the beam, and how long it lingers at each end. */
typedef struct {
  float x0, y0, x1, y1, a0, a1, corner;
} Vector;

typedef struct {
  Vector *at;
  size_t count, room;
} List;

static int add(List *list, double x0, double y0, double x1, double y1,
               double a0, double a1, double corner)
{
  if (list->count == list->room)
  {
    size_t room = list->room ? list->room * 2 : 4096;
    Vector *grown = realloc(list->at, room * sizeof *grown);
    if (!grown)
      return 0;
    list->at = grown;
    list->room = room;
  }
  Vector v = { (float) x0, (float) y0, (float) x1, (float) y1,
               (float) a0, (float) a1, (float) corner };
  list->at[list->count++] = v;
  return 1;
}

typedef struct { double s0, len, total, a0, a1, mid, tau; } Sweep;

static double dose(const Sweep *w, double s)
{
  double p = 1 + s / w->tau, q = 1 + (w->total - s) / w->tau;
  double v = w->mid + (1 - w->mid) * (w->a0 / (p*p) + w->a1 / (q*q));
  return v > 1 ? 1 : v;
}

static void put(Tube *t, int x, int y, double v)
{
  unsigned char c = (unsigned char) v;
  if (c > t->level[y*t->w + x])
    t->level[y*t->w + x] = c;
}

static void stroke(Tube *t, double x0, double y0, double x1, double y1,
                   const Sweep *sw)
{
  double core = t->core * 0.85, r = core + 1;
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
      if (d2 >= r*r)
        continue;
      double cover = d2 <= core*core ? 1 : r - sqrt(d2);
      if (cover > 0)
        put(t, x, y, 255 * cover * dose(sw, sw->s0 + along * sw->len));
    }
}

/* A soft round spot of the given radius. */
static void spot(Tube *t, double x, double y, double r, double peak)
{
  if (x < -r || y < -r || x > t->w + r || y > t->h + r)
    return;
  for (int j = (int) floor(y - r); j <= (int) ceil(y + r); j++)
    for (int i = (int) floor(x - r); i <= (int) ceil(x + r); i++)
    {
      if (i < 0 || j < 0 || i >= t->w || j >= t->h)
        continue;
      double d = hypot(i + 0.5 - x, j + 0.5 - y) / r;
      if (d < 1)
        put(t, i, j, peak * (1 - d*d) * (1 - d*d));
    }
}

/* The first `part` of a vector; `fresh` is light left over from just now. */
static void sweep(Tube *t, const Look *look, const Vector *v, double part,
                  double fresh)
{
  double length = hypot(v->x1 - v->x0, v->y1 - v->y0);
  if ((v->x0 < -9 && v->x1 < -9) || (v->y0 < -9 && v->y1 < -9) ||
      (v->x0 > t->w + 9 && v->x1 > t->w + 9) ||
      (v->y0 > t->h + 9 && v->y1 > t->h + 9))
    return;
  Sweep sw;
  sw.total = length;
  sw.a0 = v->a0;
  sw.a1 = v->a1;
  sw.tau = 7 * t->size;
  if (sw.tau > length / 4)
    sw.tau = length / 4 + 0.5;
  double quick = length / (90 * t->size);
  sw.mid = look->mid * (1.25 - 0.45 * (quick > 1 ? 1 : quick));
  sw.mid += (1 - sw.mid) * 0.8 * fresh;

  double run = length * part;
  int pieces = 1 + (int) (run / 8);
  if (pieces > 2000)
    pieces = 2000;
  sw.len = run / pieces;
  double dx = (v->x1 - v->x0) * part, dy = (v->y1 - v->y0) * part;
  for (int i = 0; i < pieces; i++)
  {
    sw.s0 = sw.len * i;
    stroke(t, v->x0 + dx * i / pieces, v->y0 + dy * i / pieces,
           v->x0 + dx * (i + 1) / pieces, v->y0 + dy * (i + 1) / pieces, &sw);
  }
  /* the hot spot fades in with the corner, so it never pops as the globe turns */
  double hot = (v->corner - 0.3) / 0.25;
  if (hot > 0)
    spot(t, v->x0, v->y0, t->core * (1.2 + look->dot * v->corner) + 1,
         255 * (0.55 + 0.45 * v->corner) * (hot > 1 ? 1 : hot));
}

/* Douglas-Peucker on the sphere, so that the vertices stay put as it turns. */
static void simplify(double (*v)[3], int from, int to, double tol, char *keep)
{
  double worst = 0;
  int at = -1;
  double d[3], dd = 0;
  for (int k = 0; k < 3; k++)
  {
    d[k] = v[to][k] - v[from][k];
    dd += d[k]*d[k];
  }
  for (int i = from + 1; i < to; i++)
  {
    double e[3], along = 0, far = 0;
    for (int k = 0; k < 3; k++)
    {
      e[k] = v[i][k] - v[from][k];
      along += e[k]*d[k];
    }
    along = dd > 0 ? along / dd : 0;
    if (along < 0) along = 0;
    if (along > 1) along = 1;
    for (int k = 0; k < 3; k++)
      far += (e[k] - along*d[k]) * (e[k] - along*d[k]);
    if (far > worst)
    {
      worst = far;
      at = i;
    }
  }
  if (at >= 0 && worst > tol*tol)
  {
    keep[at] = 1;
    simplify(v, from, at, tol, keep);
    simplify(v, at, to, tol, keep);
  }
}

/* How hard the beam turns at b: 0 straight on, 1 doubling back. */
static double turn(const double *a, const double *b, const double *c)
{
  double ux = b[0] - a[0], uy = b[1] - a[1], vx = c[0] - b[0], vy = c[1] - b[1];
  double n = hypot(ux, uy) * hypot(vx, vy);
  if (n <= 0)
    return 0;
  double cosine = (ux*vx + uy*vy) / n;
  if (cosine > 1) cosine = 1;
  if (cosine < -1) cosine = -1;
  double w = sqrt((1 - cosine) / 2) * 1.4;
  return w > 1 ? 1 : w;
}

/* The rim, then every coastline, in the order the map holds them. */
static int plot(List *list, const XEarthOptions *o, const Look *look,
                double size, double cx, double cy, double radius)
{
  double lat = o->latitude * RADIANS, lon = o->longitude * RADIANS;
  double east[3] = { cos(lon), 0, -sin(lon) };
  double north[3] = { -sin(lat)*sin(lon), cos(lat), -sin(lat)*cos(lon) };
  double front[3] = { sin(lon)*cos(lat), sin(lat), cos(lon)*cos(lat) };
  double tol = look->tolerance * size / radius;

  /* the chords a vector machine would draw for a circle */
  for (int i = 0; i < RIM_CHORDS; i++)
  {
    double u = i * 2 * 3.14159265358979323846 / RIM_CHORDS;
    double v = (i + 1) * 2 * 3.14159265358979323846 / RIM_CHORDS;
    if (!add(list, cx + radius*cos(u), cy + radius*sin(u),
             cx + radius*cos(v), cy + radius*sin(v), 0.45, 0.45, 0))
      return 0;
  }

  int longest = 0;
  for (const short *raw = map_data; raw[0] != 0; raw += 2 + 3*raw[0])
    if (raw[0] > longest)
      longest = raw[0];
  double (*ring)[3] = malloc((longest + 1) * sizeof *ring);
  double (*pick)[3] = malloc((longest + 1) * sizeof *pick);
  double (*seen)[2] = malloc((longest + 1) * sizeof *seen);
  char *keep = malloc(longest + 1);
  int ok = ring && pick && seen && keep;

  for (const short *raw = map_data; ok && raw[0] != 0; raw += 2 + 3*raw[0])
  {
    int count = raw[0];
    const short *step = raw + 2;
    long x = 0, y = 0, z = 0;
    for (int i = 0; i < count; i++)
    {
      x += step[3*i];
      y += step[3*i + 1];
      z += step[3*i + 2];
      ring[i][0] = x / MAP_SCALE;
      ring[i][1] = y / MAP_SCALE;
      ring[i][2] = z / MAP_SCALE;
    }
    for (int k = 0; k < 3; k++)
      ring[count][k] = ring[0][k];
    memset(keep, 0, count + 1);
    keep[0] = keep[count / 2] = 1;
    simplify(ring, 0, count / 2, tol, keep);
    simplify(ring, count / 2, count, tol, keep);

    int n = 0;
    for (int i = 0; i < count; i++)
      if (keep[i])
      {
        double *v = ring[i];
        pick[n][0] = v[0]*east[0] + v[1]*east[1] + v[2]*east[2];
        pick[n][1] = v[0]*north[0] + v[1]*north[1] + v[2]*north[2];
        pick[n][2] = v[0]*front[0] + v[1]*front[1] + v[2]*front[2];
        seen[n][0] = cx + pick[n][0]*radius;
        seen[n][1] = cy - pick[n][1]*radius;
        n++;
      }
    for (int i = 0; ok && i < n; i++)
    {
      int j = (i + 1) % n, before = (i + n - 1) % n, after = (j + 1) % n;
      double *a = pick[i], *b = pick[j];
      if (a[2] <= 0 && b[2] <= 0)
        continue;
      double t0 = turn(seen[before], seen[i], seen[j]);
      double t1 = turn(seen[i], seen[j], seen[after]);
      double x0 = seen[i][0], y0 = seen[i][1], x1 = seen[j][0], y1 = seen[j][1];
      /* cut the stroke where it goes behind the globe */
      double cut = a[2] / (a[2] - b[2]);
      if (a[2] <= 0 || b[2] <= 0)
      {
        double ex = cx + (a[0] + cut*(b[0] - a[0]))*radius;
        double ey = cy - (a[1] + cut*(b[1] - a[1]))*radius;
        if (a[2] <= 0) { x0 = ex; y0 = ey; t0 = 0; }
        else { x1 = ex; y1 = ey; t1 = 0; }
      }
      double span = hypot(x1 - x0, y1 - y0) / (22 * size);
      ok = add(list, x0, y0, x1, y1, 0.3 + 0.7*t0, 0.3 + 0.7*t1,
               a[2] > 0 ? t0 * (span < 1 ? span : 1) : 0);
    }
  }
  free(ring);
  free(pick);
  free(seen);
  free(keep);
  return ok;
}

/* Time the beam spends on a vector: its length and a little to turn. */
static double cost(const Vector *v, double size)
{
  return hypot(v->x1 - v->x0, v->y1 - v->y0) + 4 * size;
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
                     int amber, double gain, double drawn)
{
  int w = o->width, h = o->height;
  const Look *look = amber ? &ORANGE : &GREEN;
  Tube tube;
  List list = {0};

  if (!o->fixed_view || w < 1 || h < 1 || w > 4096 || h > 4096)
    return 0;
  xearth_frame_free(frame);
  double size = (w < h ? w : h) / 1080.0;
  double radius = (w < h ? w : h) / 2.0 * 0.99 *
                  (o->magnification > 0 ? o->magnification : 1);
  double cx = w / 2.0, cy = h / 2.0;
  int gw = w / 4 + 2, gh = h / 4 + 2;
  frame->pixels = malloc((size_t) w * h * 3);
  tube.level = calloc((size_t) w * h, 1);
  float *glow = calloc((size_t) gw * gh, sizeof *glow);
  float *pass = calloc((size_t) gw * gh, sizeof *pass);
  float *across = malloc((size_t) w * sizeof *across);
  if (!frame->pixels || !tube.level || !glow || !pass || !across ||
      !plot(&list, o, look, size, cx, cy, radius))
  {
    free(glow);
    free(pass);
    free(across);
    free(list.at);
    free(tube.level);
    xearth_frame_free(frame);
    return 0;
  }
  frame->width = w;
  frame->height = h;
  frame->stride = (size_t) w * 3;
  tube.w = w;
  tube.h = h;
  tube.size = size;
  tube.core = (size > 0.7 ? 0.75 * size : 0.5) * look->beam;

  double total = 0;
  for (size_t i = 0; i < list.count; i++)
    total += cost(&list.at[i], size);
  /* Below 0 the picture just sits there. Up to 1 the beam is drawing it for
   * the first time; past 1 it goes over it again and again. */
  int writing = drawn >= 0 && drawn < 1;
  int beam = drawn >= 0;
  double budget = beam ? (drawn - floor(drawn)) * total : total;
  double done = 0, trail = total * 0.06;
  double tip_x = -1e9, tip_y = -1e9;
  for (size_t i = 0; i < list.count && (!writing || done < budget); i++)
  {
    const Vector *v = &list.at[i];
    double need = cost(v, size), part = 1, fresh = 0;
    if (beam)
    {
      if (done <= budget && done + need > budget)
      {
        double along = (budget - done) / need;
        if (writing)
          part = along;
        tip_x = v->x0 + (v->x1 - v->x0) * along;
        tip_y = v->y0 + (v->y1 - v->y0) * along;
      }
      double age = budget - (done + need * part);
      if (!writing && done > budget)
        age += total;       /* gone over on the last time round */
      if (age < 0)
        age = 0;
      fresh = age < trail ? 1 - age / trail : 0;
    }
    sweep(&tube, look, v, part, fresh);
    done += need;
  }
  free(list.at);
  double flare = 32 * size;
  if (beam)
    spot(&tube, tip_x, tip_y, 4.5 * size + 1, 235);

  unsigned char table[256][3];
  for (int v = 0; v < 256; v++)
  {
    double hot = v > 190 ? (v - 190) / 65.0 : 0;   /* runs toward white */
    for (int k = 0; k < 3; k++)
    {
      double c = gain * (look->ground[k] + look->phosphor[k] * v / 255
                         + hot * (look->hot[k] - look->phosphor[k]));
      table[v][k] = (unsigned char) (c > 255 ? 255 : c);
    }
  }
  /* The halo: a quarter-size copy, blurred, and laid back over the lines. */
  int blur = (int) (3 * size + 0.5);
  if (blur < 1)
    blur = 1;
  for (int y = 0; y < h; y++)
    for (int x = 0; x < w; x++)
      glow[(y/4)*gw + x/4] += tube.level[y*w + x] / 16.0f;
  for (int round = 0; round < 2; round++)
  {
    box_blur(glow, pass, gh, gw, gw, 1, blur);   /* along rows */
    box_blur(pass, glow, gw, gh, 1, gw, blur);   /* down columns */
  }
  /* The faint light over the whole face of the tube. */
  int washed = look->wash[1] > 0;
  for (int x = 0; x < w; x++)
  {
    double n = (x - cx) / (w * 0.62);
    across[x] = (float) (n*n*n*n);
  }
  for (int y = 0; y < h; y++)
  {
    double gy = y / 4.0 - 0.375;
    int y0 = gy > 0 ? (int) gy : 0;
    float fy = gy > 0 ? (float) (gy - y0) : 0;
    const float *above = glow + (size_t) y0 * gw, *below = above + gw;
    unsigned char *out = frame->pixels + (size_t) y * frame->stride;
    const unsigned char *lines = tube.level + (size_t) y * w;
    double n = (y - cy) / (h * 0.40);
    float down = (float) (1 - n*n*n*n);
    float wash[3];
    for (int k = 0; k < 3; k++)
      wash[k] = (float) (gain * look->wash[k]);
    double dy = y - tip_y;
    int flaring = beam && fabs(dy) < flare;
    for (int x = 0; x < w; x++, out += 3)
    {
      int gx = x >= 2 ? (x - 2) / 4 : 0;
      float fx = x >= 2 ? ((x - 2) % 4) * 0.25f + 0.125f : 0;
      float top = above[gx] + (above[gx+1] - above[gx]) * fx;
      float low = below[gx] + (below[gx+1] - below[gx]) * fx;
      int v = lines[x] * 15 / 16 + (int) ((top + (low - top) * fy) * 0.55f);
      if (flaring)
      {
        double d = 1 - hypot(x - tip_x, dy) / flare;
        if (d > 0)
          v += (int) (100 * d * d * d);
      }
      const unsigned char *c = table[v > 255 ? 255 : v];
      out[0] = c[0];
      out[1] = c[1];
      out[2] = c[2];
      float fall = down - across[x];
      if (washed && fall > 0)
        for (int k = 0; k < 3; k++)
        {
          int lit = out[k] + (int) (fall * wash[k]);
          out[k] = (unsigned char) (lit > 255 ? 255 : lit);
        }
    }
  }
  free(glow);
  free(pass);
  free(across);
  free(tube.level);
  return 1;
}
