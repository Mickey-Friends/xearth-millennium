package io.github.mickey_friends.xearth;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

/** Keeps a globe in the lit-room or dark-room style, as the room and settings say. */
final class RoomLight implements SensorEventListener {
    private final Context context;
    private final GlobeView globe;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SensorManager sensors;
    private Darkness darkness = new Darkness();
    private boolean pending;

    private final Runnable settle = () -> {
        pending = false;
        if (darkness.settle()) {
            apply();
        }
    };

    RoomLight(Context context, GlobeView globe) {
        this.context = context;
        this.globe = globe;
    }

    void start() {
        darkness = new Darkness();
        apply();
        if (SaverSettings.nightMode(context).equals(SaverSettings.NIGHT_AUTO)) {
            sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            Sensor light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
            if (light != null) {
                sensors.registerListener(this, light, SensorManager.SENSOR_DELAY_NORMAL);
            }
        }
    }

    void stop() {
        if (sensors != null) {
            sensors.unregisterListener(this);
            sensors = null;
        }
        handler.removeCallbacks(settle);
        pending = false;
    }

    private void apply() {
        boolean dark = Look.useDark(SaverSettings.nightMode(context), darkness.isDark());
        globe.setLook(SaverSettings.style(context, dark), dark);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        boolean first = darkness.isUnknown();
        long wait = darkness.read(event.values[0]);
        if (first) {
            // Start in the right look; only later changes need to last.
            apply();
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
