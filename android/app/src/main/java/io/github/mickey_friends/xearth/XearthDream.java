package io.github.mickey_friends.xearth;

import android.service.dreams.DreamService;

/**
 * The screen saver: the globe, seen from a slow orbit, in the style chosen for
 * a lit or a dark room. A touch ends it.
 */
public final class XearthDream extends DreamService {
    private RoomLight light;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        GlobeView globe = new GlobeView(this, false, true, SaverSettings.lapSeconds(this));
        if (SaverSettings.clock(this)) {
            globe.showClock();
        }
        light = new RoomLight(this, globe);
        light.start();
        setContentView(globe);
    }

    @Override
    public void onDetachedFromWindow() {
        light.stop();
        super.onDetachedFromWindow();
    }
}
