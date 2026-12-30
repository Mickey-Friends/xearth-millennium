/* JNI host for the shared frame API: renders into an Android bitmap. */
#include "night.h"
#include "tek.h"
#include "xearth_render.h"
#include <android/bitmap.h>
#include <jni.h>
#include <pthread.h>
#include <stdint.h>

void sun_position(time_t, double *, double *);

#define MAX_PLACES 24

/* Keep in step with Look.java. */
#define STYLE_CLASSIC 0
#define STYLE_AMBER_NIGHT 1
#define STYLE_AMBER_TEK 3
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

/* The renderer keeps one global scene, and the viewer and the screen saver
 * can be alive in the same process. */
static pthread_mutex_t renderer = PTHREAD_MUTEX_INITIALIZER;

JNIEXPORT jboolean JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_render(
    JNIEnv *env, jclass cls, jobject bitmap, jboolean follow_sun,
    jdouble latitude, jdouble longitude, jdouble magnification, jint star_seed,
    jdoubleArray place_latitudes, jdoubleArray place_longitudes,
    jobjectArray place_labels, jint style, jboolean dim, jdouble drawn)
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
  if (style == STYLE_CLASSIC)
  {
    ok = xearth_render_frame(&options, &frame);
    if (ok && dim)
      scale_light(&frame, 0.30);
  }
  else
  {
    /* the other looks need the view and the sun spelled out */
    options.time = time(NULL);
    sun_position(options.time, &options.sun_latitude, &options.sun_longitude);
    options.fixed_sun = 1;
    if (follow_sun)
    {
      options.fixed_view = 1;
      options.latitude = options.sun_latitude;
      options.longitude = options.sun_longitude;
    }
    if (style == STYLE_AMBER_NIGHT)
    {
      ok = xearth_night_frame(&options, &frame);
      if (ok)
        scale_light(&frame, dim ? 1.3 : 1.7);
    }
    else
      ok = xearth_tek_frame(&options, &frame, style == STYLE_AMBER_TEK,
                            dim ? (style == STYLE_AMBER_TEK ? ORANGE_DIM : TEK_DIM) : 1.0,
                            drawn);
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
