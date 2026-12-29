package io.github.mickey_friends.xearth;

import android.service.dreams.DreamService;

/** The screen saver: the same globe, following the sun. A touch ends it. */
public final class XearthDream extends DreamService {
    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        setContentView(new GlobeView(this, false, true));
    }
}
