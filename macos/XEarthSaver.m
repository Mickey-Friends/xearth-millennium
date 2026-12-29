#import <AppKit/AppKit.h>
#import <ScreenSaver/ScreenSaver.h>
#import <CoreGraphics/CoreGraphics.h>
#include "xearth_render.h"
#include <math.h>
#include <stdbool.h>

/* Apple owns the clock callbacks and the window. The C core owns the map,
 * the palette and the overlays. All calls from this AppKit view are serial. */
static const NSTimeInterval EarthInterval = 300.0;
static const CGFloat MaxFrameSide = 2560.0;

@interface XEarthSaverView : ScreenSaverView
@end

@implementation XEarthSaverView {
    CGImageRef _globe;
    int _width, _height;
    NSTimeInterval _redrawAfter;
}

- (instancetype)initWithFrame:(NSRect)frame isPreview:(BOOL)isPreview
{
    self = [super initWithFrame:frame isPreview:isPreview];
    if (self) {
        // Don't pick a rendering mode based on isPreview. Both kinds of host
        // get the same picture, cheaply matched to the available bounds.
        self.animationTimeInterval = 1.0;
    }
    return self;
}

- (BOOL)isOpaque { return YES; }

- (void)clearFrame
{
    if (_globe) CGImageRelease(_globe);
    _globe = NULL;
    _redrawAfter = 0.0;
}

- (void)dealloc
{
    if (_globe) CGImageRelease(_globe);
}

- (void)startAnimation
{
    [super startAnimation];
    _redrawAfter = 0.0;
    [self setNeedsDisplay:YES];
}

- (void)stopAnimation
{
    [super stopAnimation];
    [self clearFrame];
}

- (void)viewDidMoveToWindow
{
    [super viewDidMoveToWindow];
    if (self.window) [self setNeedsDisplay:YES];
    else [self clearFrame];
}

- (void)setFrameSize:(NSSize)size
{
    [super setFrameSize:size];
    [self setNeedsDisplay:YES];
}

- (void)animateOneFrame
{
    NSWindow *window = self.window;
    if (!window.isVisible || self.isHiddenOrHasHiddenAncestor) return;
    if (NSProcessInfo.processInfo.systemUptime >= _redrawAfter) {
        [self setNeedsDisplay:YES];
    }
}

- (void)refreshForSize:(NSSize)size
{
    CGFloat longest = MAX(size.width, size.height);
    if (!isfinite(longest) || size.width <= 0 || size.height <= 0) return;
    if (!isfinite(size.width) || !isfinite(size.height)) return;
    CGFloat scale = MIN(1.0, MaxFrameSide / longest);
    int width = MAX(1, (int)round(size.width * scale));
    int height = MAX(1, (int)round(size.height * scale));
    NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
    if (width == _width && height == _height && now < _redrawAfter) return;

    XEarthOptions options = xearth_options();
    options.width = width;
    options.height = height;
    XEarthFrame frame = {0};
    CGImageRef image = NULL;
    if (xearth_render_frame(&options, &frame)) {
        // Copy into a Quartz-owned provider. Cached images never borrow
        // writable storage from xearth or refer to the next frame.
        CFDataRef rgb = CFDataCreate(kCFAllocatorDefault, frame.pixels,
                                     (CFIndex)(frame.stride * frame.height));
        CGDataProviderRef provider = rgb ? CGDataProviderCreateWithCFData(rgb) : NULL;
        CGColorSpaceRef color = CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
        if (provider && color) {
            image = CGImageCreate(frame.width, frame.height, 8, 24, frame.stride,
                                  color, (CGBitmapInfo)kCGImageAlphaNone,
                                  provider, NULL, false, kCGRenderingIntentDefault);
        }
        if (color) CGColorSpaceRelease(color);
        if (provider) CGDataProviderRelease(provider);
        if (rgb) CFRelease(rgb);
        xearth_frame_free(&frame);
    }
    if (image) {
        [self clearFrame];
        _globe = image;
    }
    _width = width;
    _height = height;
    _redrawAfter = now + (image ? EarthInterval : 5.0);
}

- (void)drawRect:(NSRect)dirtyRect
{
    CGRect bounds = NSRectToCGRect(self.bounds);
    CGContextRef context = NSGraphicsContext.currentContext.CGContext;
    CGContextSetRGBFillColor(context, 0.0, 0.0, 0.0, 1.0);
    CGContextFillRect(context, NSRectToCGRect(dirtyRect));
    [self refreshForSize:self.bounds.size];
    if (_globe) {
        CGContextSetInterpolationQuality(context, kCGInterpolationNone);
        CGContextDrawImage(context, bounds, _globe);
    }
}

- (BOOL)hasConfigureSheet { return NO; }
- (NSWindow *)configureSheet { return nil; }

@end
