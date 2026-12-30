/* xearth for Windows: a window on the shared frame API. The picture is the
 * original renderer's; this file only shows it and moves the viewpoint.
 *
 *   drag            turn the globe
 *   wheel           zoom
 *   double click    follow the sun again (also Home)
 *   F11             full screen (Esc leaves it)
 */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <windowsx.h>

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "xearth_render.h"

void sun_position(time_t, double *, double *);

#define REFRESH_TIMER 1
#define REFRESH_MILLIS (5 * 60 * 1000)   /* the original -wait */
#define MIN_ZOOM 0.5
#define MAX_ZOOM 12.0
#define ZOOM_STEP 1.15                   /* one wheel notch */
#define PI 3.14159265358979323846

static struct
{
  int fixed;                    /* 0 follows the sun */
  double latitude, longitude, zoom;
  int scale;                    /* screen pixels per rendered pixel */
  int dirty, dragging, fullscreen;
  POINT last;
  unsigned char *dib;           /* BGR, rows padded to 4 bytes */
  int dib_width, dib_height;
  WINDOWPLACEMENT placement;
} view;

static void redraw(HWND window)
{
  view.dirty = 1;
  InvalidateRect(window, NULL, FALSE);
}

static void render(int width, int height)
{
  XEarthOptions options = xearth_options();
  XEarthFrame frame = {0};
  size_t stride;
  int x, y;

  options.width = width;
  options.height = height;
  options.fixed_view = view.fixed;
  options.latitude = view.latitude;
  options.longitude = view.longitude;
  options.magnification = view.zoom;
  options.star_seed = 1963;     /* stars hold still while the globe turns */
  if (!xearth_render_frame(&options, &frame))
    return;

  stride = ((size_t) frame.width * 3 + 3) & ~(size_t) 3;
  free(view.dib);
  view.dib = malloc(stride * frame.height);
  view.dib_width = frame.width;
  view.dib_height = frame.height;
  for (y = 0; view.dib && y < frame.height; y++)
  {
    const unsigned char *src = frame.pixels + (size_t) y * frame.stride;
    unsigned char *dst = view.dib + (size_t) y * stride;
    for (x = 0; x < frame.width; x++, src += 3, dst += 3)
    {
      dst[0] = src[2];
      dst[1] = src[1];
      dst[2] = src[0];
    }
  }
  xearth_frame_free(&frame);
}

static void paint(HWND window)
{
  PAINTSTRUCT ps;
  RECT client;
  HDC dc = BeginPaint(window, &ps);
  GetClientRect(window, &client);
  if (client.right > 0 && client.bottom > 0)
  {
    int width = (client.right + view.scale - 1) / view.scale;
    int height = (client.bottom + view.scale - 1) / view.scale;
    if (view.dirty || width != view.dib_width || height != view.dib_height)
    {
      render(width, height);
      view.dirty = 0;
    }
    if (view.dib)
    {
      BITMAPINFO info;
      memset(&info, 0, sizeof info);
      info.bmiHeader.biSize = sizeof info.bmiHeader;
      info.bmiHeader.biWidth = view.dib_width;
      info.bmiHeader.biHeight = -view.dib_height;   /* top down */
      info.bmiHeader.biPlanes = 1;
      info.bmiHeader.biBitCount = 24;
      info.bmiHeader.biCompression = BI_RGB;
      SetStretchBltMode(dc, COLORONCOLOR);          /* keep the dither crisp */
      StretchDIBits(dc, 0, 0, view.dib_width * view.scale,
                    view.dib_height * view.scale, 0, 0, view.dib_width,
                    view.dib_height, view.dib, &info, DIB_RGB_COLORS, SRCCOPY);
    }
  }
  EndPaint(window, &ps);
}

/* Start turning from wherever the picture is now. */
static void take_control(void)
{
  if (view.fixed)
    return;
  sun_position(time(NULL), &view.latitude, &view.longitude);
  view.fixed = 1;
}

static void follow_sun(HWND window)
{
  view.fixed = 0;
  view.zoom = 1;
  redraw(window);
}

static void drag(HWND window, int dx, int dy)
{
  RECT client;
  double radius, degrees;
  GetClientRect(window, &client);
  radius = (client.right < client.bottom ? client.right : client.bottom)
           / 2.0 * 0.99 * view.zoom;      /* the renderer's own globe radius */
  if (radius <= 0)
    return;
  take_control();
  degrees = 180 / PI / radius;
  view.longitude = remainder(view.longitude - dx * degrees, 360);
  view.latitude += dy * degrees;
  if (view.latitude > 90)
    view.latitude = 90;
  if (view.latitude < -90)
    view.latitude = -90;
  redraw(window);
}

static void set_fullscreen(HWND window, int on)
{
  DWORD style = (DWORD) GetWindowLongPtr(window, GWL_STYLE);
  if (on == view.fullscreen)
    return;
  view.fullscreen = on;
  if (on)
  {
    MONITORINFO monitor;
    monitor.cbSize = sizeof monitor;
    view.placement.length = sizeof view.placement;
    GetWindowPlacement(window, &view.placement);
    GetMonitorInfo(MonitorFromWindow(window, MONITOR_DEFAULTTONEAREST), &monitor);
    SetWindowLongPtr(window, GWL_STYLE, style & ~WS_OVERLAPPEDWINDOW);
    SetWindowPos(window, HWND_TOP, monitor.rcMonitor.left, monitor.rcMonitor.top,
                 monitor.rcMonitor.right - monitor.rcMonitor.left,
                 monitor.rcMonitor.bottom - monitor.rcMonitor.top,
                 SWP_NOOWNERZORDER | SWP_FRAMECHANGED);
  }
  else
  {
    SetWindowLongPtr(window, GWL_STYLE, style | WS_OVERLAPPEDWINDOW);
    SetWindowPlacement(window, &view.placement);
    SetWindowPos(window, NULL, 0, 0, 0, 0, SWP_NOMOVE | SWP_NOSIZE |
                 SWP_NOZORDER | SWP_NOOWNERZORDER | SWP_FRAMECHANGED);
  }
}

static LRESULT CALLBACK procedure(HWND window, UINT message, WPARAM wp, LPARAM lp)
{
  switch (message)
  {
  case WM_PAINT:
    paint(window);
    return 0;
  case WM_ERASEBKGND:
    return 1;
  case WM_SIZE:
    redraw(window);
    return 0;
  case WM_TIMER:
    redraw(window);
    return 0;
  case WM_LBUTTONDOWN:
    view.dragging = 1;
    view.last.x = GET_X_LPARAM(lp);
    view.last.y = GET_Y_LPARAM(lp);
    SetCapture(window);
    return 0;
  case WM_MOUSEMOVE:
    if (view.dragging)
    {
      int dx = GET_X_LPARAM(lp) - view.last.x;
      int dy = GET_Y_LPARAM(lp) - view.last.y;
      view.last.x = GET_X_LPARAM(lp);
      view.last.y = GET_Y_LPARAM(lp);
      if (dx || dy)
        drag(window, dx, dy);
    }
    return 0;
  case WM_LBUTTONUP:
    view.dragging = 0;
    ReleaseCapture();
    return 0;
  case WM_CAPTURECHANGED:
    view.dragging = 0;
    return 0;
  case WM_LBUTTONDBLCLK:
    follow_sun(window);
    return 0;
  case WM_MOUSEWHEEL:
    view.zoom *= pow(ZOOM_STEP, GET_WHEEL_DELTA_WPARAM(wp) / (double) WHEEL_DELTA);
    if (view.zoom > MAX_ZOOM)
      view.zoom = MAX_ZOOM;
    if (view.zoom < MIN_ZOOM)
      view.zoom = MIN_ZOOM;
    redraw(window);
    return 0;
  case WM_KEYDOWN:
    if (wp == VK_HOME)
      follow_sun(window);
    else if (wp == VK_F11)
      set_fullscreen(window, !view.fullscreen);
    else if (wp == VK_ESCAPE)
      set_fullscreen(window, 0);
    return 0;
  case WM_DESTROY:
    PostQuitMessage(0);
    return 0;
  }
  return DefWindowProc(window, message, wp, lp);
}

/* --snapshot FILE.ppm [--time T] [--view LAT,LON] [--size W,H] [--zoom Z]
 * [--grid] [--label] [--nostars]: draw one frame to a file and leave, so the
 * Windows build can be checked pixel for pixel against xearth 1.1. */
static int snapshot(int argc, char **argv)
{
  XEarthOptions options = xearth_options();
  XEarthFrame frame = {0};
  const char *path = NULL;
  FILE *file;
  int i, y;

  options.width = 640;
  options.height = 480;
  for (i = 1; i < argc; i++)
  {
    const char *next = i + 1 < argc ? argv[i + 1] : "";
    if (!strcmp(argv[i], "--snapshot"))
      path = next, i++;
    else if (!strcmp(argv[i], "--time"))
      options.time = (time_t) strtoll(next, NULL, 10), i++;
    else if (!strcmp(argv[i], "--view") &&
             sscanf(next, "%lf,%lf", &options.latitude, &options.longitude) == 2)
      options.fixed_view = 1, i++;
    else if (!strcmp(argv[i], "--size") &&
             sscanf(next, "%d,%d", &options.width, &options.height) == 2)
      i++;
    else if (!strcmp(argv[i], "--zoom"))
      options.magnification = atof(next), i++;
    else if (!strcmp(argv[i], "--grid"))
      options.grid = 1;
    else if (!strcmp(argv[i], "--label"))
      options.label = 1;
    else if (!strcmp(argv[i], "--nostars"))
      options.stars = 0;
    else
      return 2;
  }
  if (!path || !xearth_render_frame(&options, &frame))
    return 2;
  file = fopen(path, "wb");
  if (!file)
    return 1;
  fprintf(file, "P6\n%d %d\n255\n", frame.width, frame.height);
  for (y = 0; y < frame.height; y++)
    fwrite(frame.pixels + (size_t) y * frame.stride, 3, frame.width, file);
  i = ferror(file) | fclose(file);
  xearth_frame_free(&frame);
  return i ? 1 : 0;
}

int main(int argc, char **argv)
{
  WNDCLASSEX wc;
  HWND window;
  MSG message;
  HINSTANCE instance = GetModuleHandle(NULL);
  HDC screen;
  int dpi;

  if (argc > 1)
    return snapshot(argc, argv);

  SetProcessDPIAware();         /* we scale in whole pixels ourselves */
  screen = GetDC(NULL);
  dpi = GetDeviceCaps(screen, LOGPIXELSX);
  ReleaseDC(NULL, screen);
  view.scale = (dpi + 48) / 96;
  if (view.scale < 1)
    view.scale = 1;
  view.zoom = 1;

  memset(&wc, 0, sizeof wc);
  wc.cbSize = sizeof wc;
  wc.style = CS_DBLCLKS;
  wc.lpfnWndProc = procedure;
  wc.hInstance = instance;
  wc.hIcon = LoadIcon(instance, MAKEINTRESOURCE(1));
  wc.hCursor = LoadCursor(NULL, IDC_HAND);
  wc.lpszClassName = "xearth";
  if (!RegisterClassEx(&wc))
    return 1;
  window = CreateWindowEx(0, "xearth", "xearth", WS_OVERLAPPEDWINDOW,
                          CW_USEDEFAULT, CW_USEDEFAULT, 800 * view.scale,
                          640 * view.scale, NULL, NULL, instance, NULL);
  if (!window)
    return 1;
  SetTimer(window, REFRESH_TIMER, REFRESH_MILLIS, NULL);
  ShowWindow(window, SW_SHOWNORMAL);
  while (GetMessage(&message, NULL, 0, 0) > 0)
  {
    TranslateMessage(&message);
    DispatchMessage(&message);
  }
  free(view.dib);
  return 0;
}
