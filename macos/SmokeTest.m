#import <AppKit/AppKit.h>
#import <CoreGraphics/CoreGraphics.h>
#import <ImageIO/ImageIO.h>
#import <ScreenSaver/ScreenSaver.h>
#include <stdio.h>
#include <stdlib.h>

static void require(BOOL ok, NSString *message)
{
    if (!ok) {
        fprintf(stderr, "%s\n", message.UTF8String);
        exit(EXIT_FAILURE);
    }
}

static void renderView(Class principal, BOOL preview, size_t width, size_t height,
                       BOOL saveImage)
{
    NSRect rect = NSMakeRect(0, 0, width, height);
    ScreenSaverView *view = [[principal alloc] initWithFrame:rect isPreview:preview];
    require(view != nil, @"Could not initialize screensaver view");
    [view startAnimation];
    [view animateOneFrame];
    CGColorSpaceRef color = CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
    CGContextRef bitmap = CGBitmapContextCreate(NULL, width, height, 8, 4*width,
        color, kCGBitmapByteOrder32Big | kCGImageAlphaPremultipliedLast);
    CGColorSpaceRelease(color);
    require(bitmap != NULL, @"Could not make test bitmap");
    [NSGraphicsContext saveGraphicsState];
    NSGraphicsContext.currentContext = [NSGraphicsContext graphicsContextWithCGContext:bitmap flipped:NO];
    [view drawRect:rect];
    [NSGraphicsContext restoreGraphicsState];
    [view stopAnimation];

    const unsigned char *pixels = CGBitmapContextGetData(bitmap);
    size_t blue = 0, green = 0, black = 0;
    for (size_t pixel = 0; pixel < width*height; ++pixel) {
        const unsigned char *p = pixels + 4*pixel;
        if (p[3] != 255) continue;
        if (p[0] == 0 && p[1] == 0 && p[2] == 0) ++black;
        if (p[2] > 16 && p[2] > p[1] && p[2] > p[0]) ++blue;
        if (p[1] > 16 && p[1] > p[2] && p[1] > p[0]) ++green;
    }
    size_t threshold = (width * height) / 100;
    require(black > threshold && blue > threshold && green > threshold,
            @"Missing space, oceans, or land in the saver frame");
    printf("%s %zux%zu: %zu black, %zu blue, %zu green pixels\n",
           preview ? "Preview" : "Full-size", width, height, black, blue, green);
    if (saveImage) {
        NSURL *url = [NSURL fileURLWithPath:@"xearth-saver-smoke.png"];
        CGImageRef image = CGBitmapContextCreateImage(bitmap);
        CGImageDestinationRef png = CGImageDestinationCreateWithURL(
            (__bridge CFURLRef)url, CFSTR("public.png"), 1, NULL);
        require(image != NULL && png != NULL, @"Could not open saver sample PNG");
        CGImageDestinationAddImage(png, image, NULL);
        require(CGImageDestinationFinalize(png), @"Could not write saver sample PNG");
        CFRelease(png);
        CGImageRelease(image);
    }
    CGContextRelease(bitmap);
}

int main(int argc, char **argv)
{
    @autoreleasepool {
        require(argc == 2, @"Give the path to xearth.saver");
        NSURL *url = [NSURL fileURLWithPath:[NSString stringWithUTF8String:argv[1]]];
        NSBundle *bundle = [NSBundle bundleWithURL:url];
        require(bundle != nil, @"Could not locate .saver bundle");
        require([bundle URLForResource:@"LICENSE" withExtension:nil] != nil &&
                [bundle URLForResource:@"ADOBE-FONT-LICENSE" withExtension:@"txt"] != nil,
                @"Missing xearth or bitmap font notices");
        NSError *error = nil;
        require([bundle loadAndReturnError:&error], error.localizedDescription ?: @"Could not load the bundle");
        Class principal = bundle.principalClass;
        require([principal isSubclassOfClass:ScreenSaverView.class],
                @"Principal class is not a ScreenSaverView");
        renderView(principal, YES, 320, 240, YES);
        renderView(principal, NO, 640, 360, NO);
    }
    return EXIT_SUCCESS;
}
