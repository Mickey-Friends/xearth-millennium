package io.github.mickey_friends.xearth;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** The viewer: drag to turn the globe, pinch to zoom, double tap to reset. */
public final class MainActivity extends Activity {
    private GlobeView globe;
    private RoomLight light;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        globe = new GlobeView(this, true, false);
        if (saved != null) {
            globe.followSun = saved.getBoolean("followSun", true);
            globe.latitude = saved.getDouble("latitude");
            globe.longitude = saved.getDouble("longitude");
            globe.zoom = saved.getDouble("zoom", 1);
        }

        FrameLayout root = new FrameLayout(this);
        root.addView(globe);
        root.addView(menuButton());
        root.addView(cornerButtons());
        setContentView(root);
        light = new RoomLight(this, globe);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Also picks up a choice just made in the settings.
        light.start();
    }

    @Override
    protected void onPause() {
        light.stop();
        super.onPause();
    }

    private View menuButton() {
        TextView button = new TextView(this);
        button.setText("\u22ee");
        button.setTextColor(0xccffffff);
        button.setTextSize(28);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription("Menu");
        int size = Math.round(56 * getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams layout =
                new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.END);
        button.setLayoutParams(layout);
        button.setOnApplyWindowInsetsListener((view, insets) -> {
            // Stay clear of the status bar and any camera cutout.
            layout.topMargin = insets.getSystemWindowInsetTop();
            layout.rightMargin = insets.getSystemWindowInsetRight();
            view.setLayoutParams(layout);
            return insets;
        });
        button.setOnClickListener(this::showMenu);
        return button;
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("Follow the sun").setOnMenuItemClickListener(item -> {
            globe.recenter();
            return true;
        });
        if (MyPlaces.load(this).labels.length > 0) {
            menu.getMenu().add("Remove my places").setOnMenuItemClickListener(item -> {
                MyPlaces.clear(this);
                globe.requestFrame();
                return true;
            });
        }
        menu.getMenu().add("Looks and motion").setOnMenuItemClickListener(item -> {
            startActivity(new Intent(this, SaverSettings.class));
            return true;
        });
        menu.getMenu().add("Set as live wallpaper").setOnMenuItemClickListener(item -> {
            try {
                startActivity(new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                new ComponentName(this, XearthWallpaper.class)));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "Look for Live wallpapers in your wallpaper settings",
                        Toast.LENGTH_LONG).show();
            }
            return true;
        });
        menu.getMenu().add("Screen saver settings").setOnMenuItemClickListener(item -> {
            try {
                startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "Look for Screen saver in the Settings app",
                        Toast.LENGTH_LONG).show();
            }
            return true;
        });
        menu.getMenu().add("About and licenses").setOnMenuItemClickListener(item -> {
            new AlertDialog.Builder(this)
                    .setTitle("xearth 1.4")
                    .setMessage(asset("LICENSE") + "\n\n" + asset("ADOBE-FONT-LICENSE.txt")
                            + "\n\n" + asset("HYG-LICENSE.txt")
                            + "\n\nSatellite orbits: CelesTrak (celestrak.org)."
                            + "\nPlanes: adsb.lol and its contributors, ODbL 1.0."
                            + "\nEarthquakes: USGS. Storms and wildfires: NASA EONET."
                            + "\nShips and trains: Fintraffic / digitraffic.fi, CC BY 4.0."
                            + "\n\nPlace names: GeoNames (geonames.org), CC BY 4.0."
                            + "\n\nRestored and ported by Instinct (instinct.com), "
                            + "with a happy human.")
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return true;
        });
        menu.show();
    }

    /** Add a place and, rightmost, re-center; in the bottom right corner. */
    private View cornerButtons() {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.addView(squareButton(R.drawable.add_place, "Add a place",
                view -> new PlacePicker(this, (label, latitude, longitude) -> {
                    MyPlaces.add(this, label, latitude, longitude);
                    globe.show(latitude, longitude);
                }).show()));
        row.addView(squareButton(R.drawable.recenter, "Re-center", view -> globe.recenter()));

        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        int margin = Math.round(12 * density);
        row.setLayoutParams(layout);
        row.setOnApplyWindowInsetsListener((view, insets) -> {
            layout.bottomMargin = insets.getSystemWindowInsetBottom() + margin;
            layout.rightMargin = insets.getSystemWindowInsetRight() + margin;
            view.setLayoutParams(layout);
            return insets;
        });
        return row;
    }

    private View squareButton(int icon, String description, View.OnClickListener action) {
        float density = getResources().getDisplayMetrics().density;
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setContentDescription(description);
        button.setTooltipText(description);
        GradientDrawable square = new GradientDrawable();
        square.setColor(0xcc202124);
        square.setStroke(Math.round(density), 0x66ffffff);
        square.setCornerRadius(6 * density);
        button.setBackground(square);
        button.setOnClickListener(action);
        int size = Math.round(52 * density);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(size, size);
        layout.leftMargin = Math.round(10 * density);
        button.setLayoutParams(layout);
        return button;
    }

    private String asset(String name) {
        try (InputStream in = getAssets().open(name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "Missing " + name;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("followSun", globe.followSun);
        out.putDouble("latitude", globe.latitude);
        out.putDouble("longitude", globe.longitude);
        out.putDouble("zoom", globe.zoom);
    }
}
