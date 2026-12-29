package io.github.mickey_friends.xearth;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;

/**
 * The screen saver: the globe, seen from a slow orbit, turning dim and amber
 * when the room is dark. A touch ends it.
 */
public final class XearthDream extends DreamService implements SensorEventListener {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private GlobeView globe;
    private SensorManager sensors;
    private Darkness darkness;
    private boolean pending;
    private final Runnable settle = () -> {
        pending = false;
        if (darkness.settle()) {
            globe.setNight(darkness.isDark());
        }
    };

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        globe = new GlobeView(this, false, true, SaverSettings.lapSeconds(this));
        String mode = SaverSettings.nightMode(this);
        if (mode.equals(SaverSettings.NIGHT_ALWAYS)) {
            globe.setNight(true);
        } else if (mode.equals(SaverSettings.NIGHT_AUTO)) {
            sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
            Sensor light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
            if (light != null) {
                darkness = new Darkness();
                sensors.registerListener(this, light, SensorManager.SENSOR_DELAY_NORMAL);
            }
        }
        setContentView(globe);
    }

    @Override
    public void onDetachedFromWindow() {
        if (sensors != null) {
            sensors.unregisterListener(this);
        }
        handler.removeCallbacks(settle);
        super.onDetachedFromWindow();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        boolean first = darkness.isUnknown();
        long wait = darkness.read(event.values[0]);
        if (first) {
            // Start in the right look; only later changes need to last.
            globe.setNight(darkness.isDark());
        } else if (wait == 0) {
            handler.removeCallbacks(settle);
            pending = false;
        } else if (!pending) {
            pending = true;
            handler.postDelayed(settle, wait);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
