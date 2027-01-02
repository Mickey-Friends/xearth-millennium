package io.github.mickey_friends.xearth;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

/**
 * Live wallpaper: the globe under the real sun behind the home screen, in the
 * style chosen for a lit or a dark room. It draws only while it can be seen,
 * orbiting unless asked to hold still, with no moving beam.
 */
public final class XearthWallpaper extends WallpaperService {
    @Override
    public Engine onCreateEngine() {
        return new Globe();
    }

    private final class Globe extends Engine {
        private GlobeView view;
        private RoomLight light;
        private boolean sized;
        private boolean visible;
        private boolean running;
        private SharedPreferences settings;
        /** Held here, as the preferences keep only a weak hold on it. */
        private final SharedPreferences.OnSharedPreferenceChangeListener changed =
                (prefs, key) -> view.outdate();

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            view = new GlobeView(XearthWallpaper.this, false, true);
            view.calm();
            light = new RoomLight(XearthWallpaper.this, view);
            settings = getSharedPreferences("saver", MODE_PRIVATE);
            settings.registerOnSharedPreferenceChangeListener(changed);
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            view.layout(0, 0, width, height);
            sized = true;
            update();
        }

        @Override
        public void onVisibilityChanged(boolean now) {
            visible = now;
            update();
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            sized = false;
            update();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onDestroy() {
            sized = false;
            update();
            settings.unregisterOnSharedPreferenceChangeListener(changed);
            super.onDestroy();
        }

        private void update() {
            boolean run = visible && sized;
            view.host(this::draw, run);
            if (run != running) {
                running = run;
                if (run) {
                    // Also picks up a style just chosen in the settings.
                    light.start();
                } else {
                    light.stop();
                }
            }
        }

        @Override
        public void onSurfaceRedrawNeeded(SurfaceHolder holder) {
            draw();
        }

        private void draw() {
            SurfaceHolder holder = getSurfaceHolder();
            if (!sized || !holder.getSurface().isValid()) {
                return;
            }
            Canvas canvas = holder.lockHardwareCanvas();
            if (canvas == null) {
                return;
            }
            try {
                view.draw(canvas);
            } finally {
                holder.unlockCanvasAndPost(canvas);
            }
        }
    }
}
