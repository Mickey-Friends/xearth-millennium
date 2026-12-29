#ifndef XEARTH_FRAME_H
#define XEARTH_FRAME_H

#include <stddef.h>

/* A packed, top-down RGB8 image. Zero-initialize before use. The renderer
 * allocates pixels; release them with xearth_frame_free(). This first split
 * retains 1.1's single renderer instance: call from one thread at a time. */
typedef struct {
  int width, height;
  size_t stride;
  unsigned char *pixels;
} XEarthFrame;

#ifdef __cplusplus
extern "C" {
#endif
void xearth_frame_free(XEarthFrame *frame);
#ifdef __cplusplus
}
#endif

#endif
