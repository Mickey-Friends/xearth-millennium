package io.github.mickey_friends.xearth;

import android.graphics.Canvas;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

/**
 * Prototype live wallpaper: the globe under the real sun behind the home
 * screen, in the style chosen for a lit or a dark room. It draws only while
 * it can be seen.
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

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            view = new GlobeView(XearthWallpaper.this, false, true);
            light = new RoomLight(XearthWallpaper.this, view);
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
            super.onDestroy();
        }

        private void update() {
            boolean run = visible && sized;
            view.host(this::draw, run);
            if (run != running) {
                running = run;
                if (run) {
                    light.start();
                } else {
                    light.stop();
                }
            }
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
