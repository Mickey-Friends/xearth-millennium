package io.github.mickey_friends.xearth;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shows the globe. Frames are rendered off the UI thread at a fraction of the
 * screen's resolution and enlarged by a whole number, so the original dots and
 * 12 pixel city labels keep their look and stay legible on a dense screen.
 */
final class GlobeView extends View {
    /** The original redraws every five minutes. */
    private static final long REFRESH_MILLIS = 5 * 60 * 1000;
    private static final double MIN_ZOOM = 0.5;
    private static final double MAX_ZOOM = 12;
    /** How long the beam takes to draw a Tektronix globe, and to go round again. */
    private static final long DRAW_MILLIS = 9000;
    private static final long RETRACE_MILLIS = 12000;
    /** A low satellite crosses a degree in about 15 seconds. */
    private static final long SATELLITE_MILLIS = 5000;
    /** A wallpaper moves its satellites far less often, and rests between. */
    private static final long WALLPAPER_SATELLITE_MILLIS = 30000;
    /** Coming back to the home screen sooner than this reuses the picture. */
    private static final long WALLPAPER_FRESH_MILLIS = 30000;
    /** Degrees the day and night view stands east of the sun, and north of the equator. */
    private static final double EVENING = 65;
    private static final double EVENING_LATITUDE = 25;

    private static final ExecutorService RENDER_THREAD =
            Executors.newSingleThreadExecutor();

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint();
    private final Rect destination = new Rect();
    private final int scale;
    private final int starSeed = (int) (System.currentTimeMillis() | 1);
    private final boolean drift;
    private final GestureDetector gestures;
    private final ScaleGestureDetector pinch;

    /** Seconds for one lap of the orbit; 0 holds the view. */
    private final int lapSeconds;
    /** Frames are reused: at many a second, new ones would churn memory. */
    private final Bitmap[] buffers = new Bitmap[3];
    /** For a live wallpaper, which has no window: what puts the view on its surface. */
    private Runnable host;
    private boolean hostShowing;
    /** The satellites' crosses that go with each buffer, and with the frame shown. */
    private final int[][] crossings = new int[3][3 + 6 * 400];
    /** Which of Twinkle's ways the crosses move. */
    private int twinkle;
    private int[] crosses;
    private final Paint crossPaint = new Paint();
    private int buffer;
    /** A wallpaper: no beam, and it stops altogether when out of sight. */
    private boolean calm;
    /** Where the wallpaper's orbit set out from. */
    private double orbitFrom;
    private long shownAt;
    private boolean outdated;
    private double startLongitude;
    private long startMillis;
    private long renderedMillis;
    private int rendered;
    /** Whether the beam is still on its first drawing, and when it set out. */
    private boolean writing;
    private long drawFrom;

    private int style = Look.CLASSIC;
    /** The tube clock under the globe, or null for none. */
    private NixieClock clock;
    private static final long CLOCK_FRAME_MILLIS = 50;
    private final Runnable tick = this::invalidate;
    private boolean dim;
    /** Screen pixels per pixel of the frame now shown. */
    private int shownScale = 1;
    private Bitmap shown;
    private boolean rendering;
    private boolean stale;
    private int refreshes;

    boolean followSun = true;
    double latitude;
    double longitude;
    double zoom = 1;

    private final Runnable nextFrame = this::requestFrame;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            refreshes++;
            requestFrame();
            ui.postDelayed(this, REFRESH_MILLIS);
        }
    };

    /**
     * @param interactive whether touch turns and zooms the globe
     * @param drift       move the picture a little at each redraw, to spare
     *                    an OLED screen that shows it for hours
     */
    GlobeView(Context context, boolean interactive, boolean drift) {
        this(context, interactive, drift, 0);
    }

    GlobeView(Context context, boolean interactive, boolean drift, int lapSeconds) {
        super(context);
        this.lapSeconds = lapSeconds;
        if (lapSeconds > 0) {
            // Set out from the daylight side.
            startLongitude = Renderer.sunPosition()[1];
            startMillis = SystemClock.elapsedRealtime();
        }
        this.drift = drift;
        scale = Math.max(1, Math.round(getResources().getDisplayMetrics().density * 0.8f));
        paint.setFilterBitmap(false);
        setBackgroundColor(Color.BLACK);
        setContentDescription("xearth globe");
        gestures = interactive ? new GestureDetector(context, new Gestures()) : null;
        pinch = interactive ? new ScaleGestureDetector(context, new Pinch()) : null;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        requestFrame();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        ui.removeCallbacks(refresh);
        ui.removeCallbacks(nextFrame);
        ui.removeCallbacks(tick);
        if (visibility == VISIBLE) {
            invalidate();
            // The sun has moved while we were away.
            requestFrame();
            ui.postDelayed(refresh, REFRESH_MILLIS);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        ui.removeCallbacks(refresh);
        ui.removeCallbacks(nextFrame);
        ui.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    /** Draws for a wallpaper, which is on screen for hours and must be cheap. */
    void calm() {
        calm = true;
        writing = false;
        orbitFrom = Renderer.sunPosition()[1];
    }

    /** Seconds for a lap of the wallpaper's orbit; 0 holds it still, as Battery Saver does. */
    private int wallpaperLap() {
        return saving() ? 0 : SaverSettings.wallpaperLap(getContext());
    }

    /** A setting changed: the picture held for the next visit will not do. */
    void outdate() {
        outdated = true;
        if (showing()) {
            requestFrame();
        }
    }

    /** Lets a wallpaper stand in for the window this view does not have. */
    void host(Runnable redraw, boolean showing) {
        host = redraw;
        hostShowing = showing;
        ui.removeCallbacks(refresh);
        ui.removeCallbacks(nextFrame);
        ui.removeCallbacks(tick);
        if (showing) {
            invalidate();
            long age = SystemClock.elapsedRealtime() - shownAt;
            if (shown == null || outdated || age >= WALLPAPER_FRESH_MILLIS
                    || calm && wallpaperLap() > 0) {
                requestFrame();
            } else if (moving()) {
                ui.postDelayed(nextFrame, WALLPAPER_FRESH_MILLIS - age);
            }
            ui.postDelayed(refresh, REFRESH_MILLIS);
        }
    }

    /** Whether something on the wallpaper's globe moves between the sun's redraws. */
    private boolean moving() {
        return !saving() && (SaverSettings.satellites(getContext())
                || SaverSettings.planes(getContext()) || SaverSettings.starlink(getContext())
                || SaverSettings.layers(getContext()) != 0);
    }

    private boolean saving() {
        PowerManager power = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        return power != null && power.isPowerSaveMode();
    }

    private boolean showing() {
        return host != null ? hostShowing
                : isAttachedToWindow() && getWindowVisibility() == VISIBLE;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (host != null && hostShowing) {
            host.run();
        }
    }

    /** Draws a new frame. Requests made while one is in progress are merged. */
    void requestFrame() {
        // Vectors are cheap to draw and want every pixel of the screen.
        final int frameScale = Look.isVector(style) ? 1 : scale;
        int width = getWidth() / frameScale;
        int height = getHeight() / frameScale;
        if (width < 1 || height < 1) {
            return;
        }
        if (rendering) {
            stale = true;
            return;
        }
        rendering = true;
        stale = false;
        double beam = -1;
        if (Look.isVector(style) && !calm) {
            long now = SystemClock.elapsedRealtime();
            if (drawFrom == 0) {
                drawFrom = now;
            }
            long since = now - drawFrom;
            if (since >= DRAW_MILLIS) {
                finishWriting();
            }
            beam = since < DRAW_MILLIS ? since / (double) DRAW_MILLIS
                    : 1 + (since - DRAW_MILLIS) / (double) RETRACE_MILLIS;
        }
        final double drawn = beam;
        boolean sun = followSun;
        double lat = latitude;
        double lon = longitude;
        if (lapSeconds > 0) {
            // The orbit waits for the first drawing.
            long now = writing ? drawFrom : SystemClock.elapsedRealtime();
            double laps = (now - startMillis) / (lapSeconds * 1000.0);
            double[] view = Orbit.position(laps, startLongitude);
            sun = false;
            lat = view[0];
            lon = view[1];
        }
        if (calm) {
            outdated = false;
            // Stand east of the sun, so that night is in view too.
            int lap = wallpaperLap();
            if (sun && lap > 0) {
                double[] view = Orbit.position(
                        SystemClock.elapsedRealtime() / (lap * 1000.0), orbitFrom);
                lat = view[0];
                lon = view[1];
                sun = false;
            } else if (sun && SaverSettings.terminator(getContext())) {
                lon = Math.IEEEremainder(Renderer.sunPosition()[1] + EVENING, 360);
                lat = EVENING_LATITUDE;
                sun = false;
            }
            if ((getContext().getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Log.d("xearth", "wallpaper frame");
            }
        }
        final boolean followTheSun = sun;
        final int drawStyle = style;
        final boolean drawDim = dim;
        final double viewLatitude = lat;
        final double viewLongitude = lon;
        final double magnification = zoom;
        final MyPlaces places = MyPlaces.load(getContext());
        final int sky = SaverSettings.stars(getContext());
        final boolean satellites = SaverSettings.satellites(getContext());
        if (satellites) {
            Satellites.BRIGHT.refresh(getContext(), null);
        }
        // A wallpaper only wiggles: the other ways cost more frames.
        twinkle = calm ? Twinkle.WIGGLE : SaverSettings.twinkle(getContext());
        if (satellites && twinkle == Twinkle.BRIGHTNESS) {
            Sizes.refresh(getContext());
        }
        final boolean starlink = SaverSettings.starlink(getContext());
        if (starlink) {
            Satellites.STARLINK.refresh(getContext(), null);
        }
        final boolean planes = SaverSettings.planes(getContext());
        if (planes) {
            Planes.refresh(getContext(), null);
        }
        buffer = (buffer + 1) % buffers.length;
        Bitmap reused = buffers[buffer];
        if (reused == null || reused.getWidth() != width || reused.getHeight() != height) {
            reused = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            buffers[buffer] = reused;
        }
        final int layers = SaverSettings.layers(getContext());
        if (layers != 0) {
            Layers.refresh(getContext(), layers, null);
        }
        final Bitmap frame = reused;
        final int[] found = crossings[buffer];
        found[0] = 0;
        RENDER_THREAD.execute(() -> {
            long began = SystemClock.elapsedRealtime();
            boolean ok = Renderer.render(frame, followTheSun, viewLatitude, viewLongitude,
                    magnification, starSeed,
                    places.latitudes, places.longitudes, places.labels, drawStyle, drawDim,
                    drawn, sky, satellites, planes, starlink, layers, found);
            long took = SystemClock.elapsedRealtime() - began;
            ui.post(() -> {
                rendering = false;
                if (ok) {
                    shown = frame;
                    crosses = found;
                    shownScale = frameScale;
                    shownAt = SystemClock.elapsedRealtime();
                    invalidate();
                }
                if (stale) {
                    requestFrame();
                } else if (calm) {
                    ui.removeCallbacks(nextFrame);
                    int lap = wallpaperLap();
                    if (showing() && lap > 0) {
                        // About 15 frames a second for the quick lap, 6 for the slow one.
                        long interval = lap > 120 ? 166 : 66;
                        ui.postDelayed(nextFrame, Math.max(20, interval - took));
                    } else if (showing() && moving()) {
                        ui.postDelayed(nextFrame, WALLPAPER_SATELLITE_MILLIS);
                    }
                } else if ((lapSeconds > 0 || Look.isVector(drawStyle) || satellites || planes || starlink
                        || layers != 0)
                        && showing()) {
                    // A vector picture never rests: the beam keeps going round.
                    if (lapSeconds > 0 && !writing) {
                        logPace(took);
                    }
                    long interval = writing ? 33
                            : lapSeconds > 0
                            ? Orbit.frameMillis(lapSeconds, Look.isVector(drawStyle))
                            : Look.isVector(drawStyle) ? 33 : SATELLITE_MILLIS;
                    ui.removeCallbacks(nextFrame);
                    ui.postDelayed(nextFrame, Math.max(10, interval - took));
                }
            });
        });
    }

    private void logPace(long took) {
        renderedMillis += took;
        if (++rendered == 50) {
            Log.i("xearth", "orbit render average ms: " + renderedMillis / rendered);
            rendered = 0;
            renderedMillis = 0;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (shown != null) {
            drawGlobe(canvas);
        }
        boolean twinkling = crosses != null && crosses[0] > 0;
        if (twinkling) {
            drawCrosses(canvas);
        }
        if (clock != null) {
            clock.draw(canvas, getWidth(), getHeight(), dim);
            // The tubes are never quite still.
            ui.removeCallbacks(tick);
            ui.postDelayed(tick, CLOCK_FRAME_MILLIS);
        } else if (twinkling && (!calm || wallpaperLap() > 0)) {
            // Only the view redraws; the globe underneath is the same bitmap.
            ui.removeCallbacks(tick);
            ui.postDelayed(tick, twinkle == Twinkle.WIGGLE
                    ? Twinkle.untilNext(SystemClock.uptimeMillis()) : Twinkle.SMOOTH_MILLIS);
        }
    }

    /** Over the globe just drawn, so destination is where that went. */
    private void drawCrosses(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        int dot = crosses[2];
        int size = dot * shownScale;
        int color = crosses[1];
        float[] look = new float[4];
        int sunlit = 0;
        for (int n = 0; n < crosses[0]; n++) {
            sunlit += crosses[3 + 6 * n + 5];
        }
        int flash = Twinkle.glintChoice(now, sunlit);
        float strength = Twinkle.glintStrength(now);
        int seen = 0;
        for (int n = 0; n < crosses[0]; n++) {
            int at = 3 + 6 * n;
            int number = crosses[at + 3];
            boolean lit = crosses[at + 5] != 0;
            Twinkle.look(look, twinkle, now, number, crosses[at + 2], crosses[at + 4],
                    lit, Sizes.of(number));
            float x = destination.left + (crosses[at] + look[0] * dot) * shownScale;
            float y = destination.top + (crosses[at + 1] + look[1] * dot) * shownScale;
            float reach = (int) look[2] * size;
            boolean glinting = twinkle == Twinkle.GLINT && lit && seen++ == flash
                    && strength > 0;
            crossPaint.setColor(Twinkle.shade(color, look[3], glinting ? strength : 0));
            if (glinting) {
                reach += Math.round(4 * strength) * size;
            }
            canvas.drawRect(x - reach, y, x + reach + size, y + size, crossPaint);
            canvas.drawRect(x, y - reach, x + size, y + reach + size, crossPaint);
            if (glinting && strength > 0.5f) {
                // The flare's core, and short rays on the slant.
                canvas.drawRect(x - size, y - size, x + 2 * size, y + 2 * size, crossPaint);
                for (int k = 2; k <= 3; k++) {
                    for (int sx = -1; sx <= 1; sx += 2) {
                        for (int sy = -1; sy <= 1; sy += 2) {
                            float px = x + sx * k * size;
                            float py = y + sy * k * size;
                            canvas.drawRect(px, py, px + size, py + size, crossPaint);
                        }
                    }
                }
            }
        }
    }

    private void drawGlobe(Canvas canvas) {
        int dx = 0;
        int dy = 0;
        if (drift) {
            // A slow square walk of a few pixels.
            int step = refreshes % 16;
            dx = (step < 8 ? step - 4 : 12 - step) * scale;
            int quarter = (step + 4) % 16;
            dy = (quarter < 8 ? quarter - 4 : 12 - quarter) * scale;
        }
        destination.set(dx, dy, dx + shown.getWidth() * shownScale, dy + shown.getHeight() * shownScale);
        canvas.drawBitmap(shown, null, destination, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (gestures == null) {
            return false;
        }
        pinch.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return true;
    }

    /** The style to draw in, and whether to hold its light down. */
    void setLook(int newStyle, boolean newDim) {
        if (style != newStyle || dim != newDim) {
            if (style != newStyle) {
                // A vector look arrives the way a tube would show it: drawn.
                finishWriting();
                writing = !calm && Look.isVector(newStyle);
                drawFrom = 0;
            }
            style = newStyle;
            dim = newDim;
            requestFrame();
        }
    }

    /** Ends the first drawing, and lets the orbit carry on from where it waited. */
    private void finishWriting() {
        if (writing && drawFrom != 0) {
            startMillis += Math.min(DRAW_MILLIS, SystemClock.elapsedRealtime() - drawFrom);
        }
        writing = false;
    }

    void showClock() {
        clock = new NixieClock(getContext());
        invalidate();
    }

    /** Back to the original view: under the sun, at normal size. */
    void recenter() {
        followSun = true;
        zoom = 1;
        requestFrame();
    }

    /** Turns the globe to face a point and leaves it there. */
    void show(double lat, double lon) {
        followSun = false;
        latitude = lat;
        longitude = lon;
        requestFrame();
    }

    /** Stops following the sun, keeping the view where it is now. */
    private void takeControl() {
        if (followSun) {
            double[] sun = Renderer.sunPosition();
            latitude = sun[0];
            longitude = sun[1];
            followSun = false;
        }
    }

    private final class Gestures extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDown(MotionEvent event) {
            if (writing) {
                // A touch skips to the finished globe.
                finishWriting();
                drawFrom = SystemClock.elapsedRealtime() - DRAW_MILLIS;
                requestFrame();
            }
            return true;
        }

        @Override
        public boolean onScroll(MotionEvent start, MotionEvent now, float dx, float dy) {
            if (pinch.isInProgress() || now.getPointerCount() > 1) {
                return true;
            }
            takeControl();
            // Screen radius of the globe, matching the renderer's own scale.
            double radius = Math.min(getWidth(), getHeight()) / 2.0 * 0.99 * zoom;
            double degrees = Math.toDegrees(1 / radius);
            longitude = Math.IEEEremainder(longitude + dx * degrees, 360);
            latitude = Math.max(-90, Math.min(90, latitude - dy * degrees));
            requestFrame();
            return true;
        }

        @Override
        public boolean onDoubleTap(MotionEvent event) {
            recenter();
            return true;
        }
    }

    private final class Pinch extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * detector.getScaleFactor()));
            requestFrame();
            return true;
        }
    }
}
