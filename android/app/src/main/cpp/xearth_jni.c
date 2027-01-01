/* JNI host for the shared frame API: renders into an Android bitmap. */
#include "night.h"
#include "sky.h"
#include "tek.h"
#include "xearth_render.h"
#include <android/bitmap.h>
#include <jni.h>
#include <math.h>
#include <pthread.h>
#include <stdint.h>
#include <stdlib.h>

void sun_position(time_t, double *, double *);

#define MAX_PLACES 24

/* Keep in step with Look.java. */
#define STYLE_CLASSIC 0
#define STYLE_AMBER_NIGHT 1
#define STYLE_AMBER_TEK 3
#define SKY_NONE 0         /* keep in step with SaverSettings.java */
#define SKY_OLD_SCHOOL 1
#define SKY_REAL 2
#define MAX_SATELLITES 400
#define MAX_PLANES 2000
#define MAX_ITEMS 1200
#define MAX_SWARM 16000
#define SWARM_SECONDS 10
#define TEK_DIM 0.36
#define ORANGE_DIM 0.62   /* orange carries less light than green or amber */

static void scale_light(XEarthFrame *frame, double by)
{
  unsigned char table[256];
  for (int v = 0; v < 256; v++)
    table[v] = (unsigned char) (v * by > 255 ? 255 : v * by);
  for (size_t i = 0, n = frame->stride * frame->height; i < n; i++)
    frame->pixels[i] = table[frame->pixels[i]];
}

static XEarthElements satellite[MAX_SATELLITES];
static int satellite_count;
static XEarthPlane plane[MAX_PLANES];
static int plane_count;
static XEarthItem item[XEARTH_KINDS][MAX_ITEMS];
static int item_count[XEARTH_KINDS];
static XEarthElements swarm[MAX_SWARM];
static float swarm_at[3 * MAX_SWARM];
static int swarm_count;
static time_t swarm_time;

/* Thousands of orbits are too many to work out at every frame. */
static void place_swarm(time_t now)
{
  if (swarm_time && llabs((long long) (now - swarm_time)) < SWARM_SECONDS)
    return;
  swarm_time = now;
  for (int i = 0; i < swarm_count; i++)
  {
    double p[3] = { 0, 0, 0 };
    if (fabs((double) now - swarm[i].epoch) > 14 * 86400 ||
        !xearth_sgp4(&swarm[i], (double) now, p))
      p[0] = p[1] = p[2] = 0;
    for (int k = 0; k < 3; k++)
      swarm_at[3 * i + k] = (float) p[k];
  }
}

/* The renderer keeps one global scene, and the viewer and the screen saver
 * can be alive in the same process. */
static pthread_mutex_t renderer = PTHREAD_MUTEX_INITIALIZER;

JNIEXPORT jboolean JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_render(
    JNIEnv *env, jclass cls, jobject bitmap, jboolean follow_sun,
    jdouble latitude, jdouble longitude, jdouble magnification, jint star_seed,
    jdoubleArray place_latitudes, jdoubleArray place_longitudes,
    jobjectArray place_labels, jint style, jboolean dim, jdouble drawn,
    jint sky, jboolean satellites, jboolean planes, jboolean starlink,
    jint layers, jintArray crosses)
{
  AndroidBitmapInfo info;
  XEarthFrame frame = {0};
  XEarthOptions options = xearth_options();
  void *pixels;
  int ok;
  (void) cls;

  if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
      info.format != ANDROID_BITMAP_FORMAT_RGBA_8888)
    return JNI_FALSE;

  options.width = (int) info.width;
  options.height = (int) info.height;
  options.fixed_view = !follow_sun;
  options.latitude = latitude;
  options.longitude = longitude;
  options.magnification = magnification;
  options.star_seed = (unsigned) star_seed;
  options.stars = sky == SKY_OLD_SCHOOL;

  XEarthMarker markers[MAX_PLACES];
  jstring labels[MAX_PLACES];
  int count = (*env)->GetArrayLength(env, place_labels);
  if (count > MAX_PLACES)
    count = MAX_PLACES;
  for (int i = 0; i < count; i++)
  {
    (*env)->GetDoubleArrayRegion(env, place_latitudes, i, 1, &markers[i].latitude);
    (*env)->GetDoubleArrayRegion(env, place_longitudes, i, 1, &markers[i].longitude);
    labels[i] = (*env)->GetObjectArrayElement(env, place_labels, i);
    markers[i].label = (*env)->GetStringUTFChars(env, labels[i], NULL);
    if (!markers[i].label)
    {
      count = i;
      break;
    }
  }
  options.extra_markers = markers;
  options.extra_marker_count = count;

  pthread_mutex_lock(&renderer);
  /* one instant for the globe and for whatever is painted around it */
  options.time = time(NULL);
  sun_position(options.time, &options.sun_latitude, &options.sun_longitude);
  options.fixed_sun = 1;
  if (follow_sun)
  {
    options.fixed_view = 1;
    options.latitude = options.sun_latitude;
    options.longitude = options.sun_longitude;
  }
  XEarthView view = { options.latitude, options.longitude,
                      options.magnification, options.time };
  /* the one-color looks paint the sky in their own light */
  static const unsigned char ORANGE[3] = { 255, 170, 100 };
  static const unsigned char GREEN[3] = { 150, 255, 210 };
  const unsigned char *tint = style == STYLE_CLASSIC ? NULL :
      style == STYLE_AMBER_NIGHT || style == STYLE_AMBER_TEK ? ORANGE : GREEN;
  /* in a dark room their sky is held down too; classic dims all at once */
  unsigned char held[3];
  if (tint && dim)
  {
    for (int i = 0; i < 3; i++)
      held[i] = (unsigned char) (tint[i] * 0.6);
    tint = held;
  }
  int vector = style != STYLE_CLASSIC && style != STYLE_AMBER_NIGHT;
  /* vector frames are drawn at every pixel of the screen */
  int dot = 1;
  if (vector)
  {
    int side = options.width < options.height ? options.width : options.height;
    dot = side / 500 + 1;
  }
  double by = 1.0;

  if (style == STYLE_CLASSIC)
  {
    ok = xearth_render_frame(&options, &frame);
    if (dim)
      by = 0.30;
  }
  else if (style == STYLE_AMBER_NIGHT)
  {
    ok = xearth_night_frame(&options, &frame);
    by = dim ? 1.3 : 1.7;
  }
  else
    ok = xearth_tek_frame(&options, &frame, style == STYLE_AMBER_TEK,
                          dim ? (style == STYLE_AMBER_TEK ? ORANGE_DIM : TEK_DIM) : 1.0,
                          drawn);
  if (ok)
  {
    if (style == STYLE_AMBER_NIGHT)
      scale_light(&frame, by);
    if (sky == SKY_REAL)
      xearth_sky_stars(&frame, &view, tint, dot);
    if (starlink)
    {
      place_swarm(options.time);
      xearth_sky_swarm(&frame, &view, swarm_at, swarm_count, tint, dot);
    }
    /* bit k of layers: kind k; the bit past the kinds: Sun, Moon and planets */
    static const int ORDER[XEARTH_KINDS] = { XEARTH_SHIPS, XEARTH_TRAINS,
        XEARTH_FIRES, XEARTH_QUAKES, XEARTH_STORMS };
    for (int k = 0; k < XEARTH_KINDS; k++)
      if (layers & (1 << ORDER[k]))
        xearth_sky_items(&frame, &view, ORDER[k], item[ORDER[k]],
                         item_count[ORDER[k]], tint, dot);
    if (layers & (1 << XEARTH_KINDS))
      xearth_sky_bodies(&frame, &view, tint, dot);
    if (planes)
      xearth_sky_planes(&frame, &view, plane, plane_count, tint, dot);
    if (satellites)
    {
      /* crosses: how many, their color, their grain, then x, y, arm, number
       * of each, for the view to draw and twinkle */
      static XEarthMark marks[MAX_SATELLITES];
      int found = xearth_sky_satellites(&frame, &view, satellite,
                                        satellite_count, tint, dot,
                                        crosses ? marks : NULL);
      if (crosses &&
          (*env)->GetArrayLength(env, crosses) >= 3 + 6 * MAX_SATELLITES)
      {
        static const unsigned char GOLD[3] = { 255, 240, 150 };
        const unsigned char *paint = tint ? tint : GOLD;
        double level = style == STYLE_CLASSIC && dim ? by : 1.0;
        jint head[3] = { found, (jint) (0xff000000u |
            (unsigned) (paint[0] * level) << 16 |
            (unsigned) (paint[1] * level) << 8 |
            (unsigned) (paint[2] * level)), dot };
        (*env)->SetIntArrayRegion(env, crosses, 0, 3, head);
        for (int i = 0; i < found; i++)
        {
          jint mark[6] = { marks[i].x, marks[i].y, marks[i].arm,
                           marks[i].number, marks[i].altitude, marks[i].lit };
          (*env)->SetIntArrayRegion(env, crosses, 3 + 6 * i, 6, mark);
        }
      }
    }
    if (style == STYLE_CLASSIC && dim)
      scale_light(&frame, by);
  }
  pthread_mutex_unlock(&renderer);
  for (int i = 0; i < count; i++)
    (*env)->ReleaseStringUTFChars(env, labels[i], markers[i].label);
  if (!ok)
    return JNI_FALSE;

  if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS)
  {
    xearth_frame_free(&frame);
    return JNI_FALSE;
  }
  for (int y = 0; y < frame.height; y++)
  {
    const unsigned char *src = frame.pixels + (size_t) y * frame.stride;
    unsigned char *dst = (unsigned char *) pixels + (size_t) y * info.stride;
    for (int x = 0; x < frame.width; x++, src += 3, dst += 4)
    {
      dst[0] = src[0];
      dst[1] = src[1];
      dst[2] = src[2];
      dst[3] = 255;
    }
  }
  AndroidBitmap_unlockPixels(env, bitmap);
  xearth_frame_free(&frame);
  return JNI_TRUE;
}

/* Where the original default view looks right now: straight down the sun. */
JNIEXPORT jdoubleArray JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_sunPosition(JNIEnv *env, jclass cls)
{
  double position[2];
  jdoubleArray result = (*env)->NewDoubleArray(env, 2);
  (void) cls;

  pthread_mutex_lock(&renderer);
  sun_position(time(NULL), &position[0], &position[1]);
  pthread_mutex_unlock(&renderer);
  if (result)
    (*env)->SetDoubleArrayRegion(env, result, 0, 2, position);
  return result;
}

/* Eight numbers a satellite, in the order of XEarthElements. */
static int take_elements(JNIEnv *env, jdoubleArray values, jintArray numbers,
                         XEarthElements *into, int most)
{
  int count = (*env)->GetArrayLength(env, numbers);
  if (count > most)
    count = most;
  for (int i = 0; i < count; i++)
  {
    double v[8];
    jint number;
    (*env)->GetDoubleArrayRegion(env, values, 8 * i, 8, v);
    (*env)->GetIntArrayRegion(env, numbers, i, 1, &number);
    into[i] = (XEarthElements) { v[0], v[1], v[2], v[3], v[4], v[5],
                                 v[6], v[7], number };
  }
  return count;
}

JNIEXPORT void JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_setSatellites(
    JNIEnv *env, jclass cls, jdoubleArray values, jintArray numbers)
{
  (void) cls;
  pthread_mutex_lock(&renderer);
  satellite_count = take_elements(env, values, numbers, satellite,
                                  MAX_SATELLITES);
  pthread_mutex_unlock(&renderer);
}

JNIEXPORT void JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_setStarlink(
    JNIEnv *env, jclass cls, jdoubleArray values, jintArray numbers)
{
  (void) cls;
  pthread_mutex_lock(&renderer);
  swarm_count = take_elements(env, values, numbers, swarm, MAX_SWARM);
  swarm_time = 0;
  pthread_mutex_unlock(&renderer);
}

/* Five numbers a plane, in the order of XEarthPlane. */
JNIEXPORT void JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_setPlanes(
    JNIEnv *env, jclass cls, jdoubleArray values)
{
  (void) cls;
  int count = (*env)->GetArrayLength(env, values) / 5;
  if (count > MAX_PLANES)
    count = MAX_PLANES;
  pthread_mutex_lock(&renderer);
  for (int i = 0; i < count; i++)
  {
    double v[5];
    (*env)->GetDoubleArrayRegion(env, values, 5 * i, 5, v);
    plane[i] = (XEarthPlane) { v[0], v[1], v[2], v[3], v[4] };
  }
  plane_count = count;
  pthread_mutex_unlock(&renderer);
}

/* Four numbers a thing, in the order of XEarthItem. */
JNIEXPORT void JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_setItems(
    JNIEnv *env, jclass cls, jint kind, jfloatArray values)
{
  (void) cls;
  if (kind < 0 || kind >= XEARTH_KINDS)
    return;
  int count = (*env)->GetArrayLength(env, values) / 4;
  if (count > MAX_ITEMS)
    count = MAX_ITEMS;
  pthread_mutex_lock(&renderer);
  (*env)->GetFloatArrayRegion(env, values, 0, 4 * count, (jfloat *) item[kind]);
  item_count[kind] = count;
  pthread_mutex_unlock(&renderer);
}
