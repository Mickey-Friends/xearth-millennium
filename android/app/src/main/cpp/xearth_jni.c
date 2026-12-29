/* JNI host for the shared frame API: renders into an Android bitmap. */
#include "xearth_render.h"
#include <android/bitmap.h>
#include <jni.h>
#include <pthread.h>
#include <stdint.h>

void sun_position(time_t, double *, double *);

/* The renderer keeps one global scene, and the viewer and the screen saver
 * can be alive in the same process. */
static pthread_mutex_t renderer = PTHREAD_MUTEX_INITIALIZER;

JNIEXPORT jboolean JNICALL
Java_io_github_mickey_1friends_xearth_Renderer_render(
    JNIEnv *env, jclass cls, jobject bitmap, jboolean follow_sun,
    jdouble latitude, jdouble longitude, jdouble magnification, jint star_seed)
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

  pthread_mutex_lock(&renderer);
  ok = xearth_render_frame(&options, &frame);
  pthread_mutex_unlock(&renderer);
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
