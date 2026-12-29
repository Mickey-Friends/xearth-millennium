package io.github.mickey_friends.xearth;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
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

    private Bitmap shown;
    private boolean rendering;
    private boolean stale;
    private int refreshes;

    boolean followSun = true;
    double latitude;
    double longitude;
    double zoom = 1;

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
        super(context);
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
        if (visibility == VISIBLE) {
            // The sun has moved while we were away.
            requestFrame();
            ui.postDelayed(refresh, REFRESH_MILLIS);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        ui.removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    /** Draws a new frame. Requests made while one is in progress are merged. */
    void requestFrame() {
        int width = getWidth() / scale;
        int height = getHeight() / scale;
        if (width < 1 || height < 1) {
            return;
        }
        if (rendering) {
            stale = true;
            return;
        }
        rendering = true;
        stale = false;
        final boolean sun = followSun;
        final double lat = latitude;
        final double lon = longitude;
        final double magnification = zoom;
        final MyPlaces places = MyPlaces.load(getContext());
        RENDER_THREAD.execute(() -> {
            Bitmap frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            boolean ok = Renderer.render(frame, sun, lat, lon, magnification, starSeed,
                    places.latitudes, places.longitudes, places.labels);
            ui.post(() -> {
                rendering = false;
                if (ok) {
                    shown = frame;
                    invalidate();
                }
                if (stale) {
                    requestFrame();
                }
            });
        });
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (shown == null) {
            return;
        }
        int dx = 0;
        int dy = 0;
        if (drift) {
            // A slow square walk of a few pixels.
            int step = refreshes % 16;
            dx = (step < 8 ? step - 4 : 12 - step) * scale;
            int quarter = (step + 4) % 16;
            dy = (quarter < 8 ? quarter - 4 : 12 - quarter) * scale;
        }
        destination.set(dx, dy, dx + shown.getWidth() * scale, dy + shown.getHeight() * scale);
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
