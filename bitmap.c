#include "overlay.h"
#include <stdint.h>
#include <string.h>

typedef struct {
  int width, height, left, bottom, advance;
  uint16_t rows[20];
} Glyph;

#include "bitmap_font.h"

static const Glyph *glyph(unsigned char c)
{
  return glyphs[c].advance ? &glyphs[c] : &glyphs[0];
}

static void pixel(XEarthFrame *frame, OverlayInk ink, int x, int y)
{
  static const unsigned char rgb[][3] = {{0, 0, 0}, {255, 255, 255}, {255, 0, 0}};
  if (x >= 0 && x < frame->width && y >= 0 && y < frame->height)
    memcpy(frame->pixels + (size_t)y * frame->stride + 3*x, rgb[ink], 3);
}

static TextBounds measure(void *context, const char *text)
{
  (void)context;
  TextBounds b = {0};
  int advance = 0;
  for (const unsigned char *s = (const unsigned char *)text; *s; ++s)
  {
    const Glyph *g = glyph(*s);
    int left = advance + g->left, right = left + g->width;
    int ascent = g->height + g->bottom, descent = -g->bottom;
    if (!advance || left < b.left) b.left = left;
    if (!advance || right > b.right) b.right = right;
    if (!advance || ascent > b.ascent) b.ascent = ascent;
    if (!advance || descent > b.descent) b.descent = descent;
    advance += g->advance;
  }
  return b;
}

static void text(void *context, OverlayInk ink, int x, int y, const char *label)
{
  for (const unsigned char *s = (const unsigned char *)label; *s; ++s)
  {
    const Glyph *g = glyph(*s);
    for (int row = 0; row < g->height; ++row)
      for (int col = 0; col < g->width; ++col)
        if (g->rows[row] & (0x8000u >> col))
          pixel(context, ink, x + g->left + col, y - g->height - g->bottom + row);
    x += g->advance;
  }
}

static void ring(void *context, OverlayInk ink, int x, int y, int radius)
{
  /* X11's three legacy one-pixel circle masks, on a common 7x7 grid.
   * The test fixture compares these to actual server rasterization. */
  static const uint8_t mask[3][7] = {
    {0, 0, 28, 20, 28, 0, 0},
    {0, 28, 34, 34, 34, 28, 0},
    {28, 34, 65, 65, 65, 34, 28}
  };
  for (int row = 0; row < 7; ++row)
    for (int col = 0; col < 7; ++col)
      if (mask[radius-1][row] & (1u << col))
        pixel(context, ink, x + col - 3, y + row - 3);
}

void xearth_frame_overlays(XEarthFrame *frame, int x, int y, int align)
{
  OverlayPainter painter = {frame, bitmap_ascent, bitmap_descent, measure, text, ring};
  xearth_overlays(&painter, x, y, align);
}
