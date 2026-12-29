#include "xearth.h"
#include "frame.h"
#include "overlay.h"
#include <png.h>

void png_output(int x, int y, int align)
{
  XEarthFrame frame = {0};
  png_image image = {0};
  xearth_frame_render(&frame, 1);
  xearth_frame_overlays(&frame, x, y, align);
  image.version = PNG_IMAGE_VERSION;
  image.width = frame.width;
  image.height = frame.height;
  image.format = PNG_FORMAT_RGB;
  int ok = png_image_write_to_stdio(&image, stdout, 0, frame.pixels,
                                   (png_int_32)frame.stride, NULL);
  xearth_frame_free(&frame);
  if (!ok) fatal(image.message);
  png_image_free(&image);
  if (fflush(stdout) == EOF) fatal("unable to write PNG to stdout");
}
