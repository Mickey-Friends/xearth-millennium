package io.github.mickey_friends.xearth;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** How the globe looks in a lit and a dark room, and how the screen saver moves. */
public final class SaverSettings extends Activity {
    private static final int SLOW_LAP = 300;
    private static final int DEFAULT_LAP = 60;
    static final String NIGHT_AUTO = "auto";
    static final String NIGHT_ALWAYS = "always";
    static final String NIGHT_NEVER = "never";
    /* Keep in step with xearth_jni.c. */
    static final int SKY_NONE = 0;
    static final int SKY_OLD_SCHOOL = 1;
    static final int SKY_REAL = 2;

    private final ExecutorService pictures = Executors.newSingleThreadExecutor();
    private float density;

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("saver", Context.MODE_PRIVATE);
    }

    static int lapSeconds(Context context) {
        return store(context).getInt("lapSeconds", DEFAULT_LAP);
    }

    /** Which of the two choices to show: the room's, or one held. */
    static String nightMode(Context context) {
        return store(context).getString("night", NIGHT_AUTO);
    }

    /** One of Twinkle's ways; the plain wiggle unless chosen. */
    static int twinkle(Context context) {
        return store(context).getInt("twinkle", Twinkle.WIGGLE);
    }

    static int stars(Context context) {
        return store(context).getInt("stars", SKY_REAL);
    }

    /** Which of the other layers are on, a bit each, in Layers' order. */
    static int layers(Context context) {
        int on = 0;
        for (int i = 0; i < Layers.KEYS.length; i++) {
            if (store(context).getBoolean(Layers.KEYS[i], false)) {
                on |= 1 << i;
            }
        }
        return on;
    }

    static boolean starlink(Context context) {
        return store(context).getBoolean("starlink", false);
    }

    static boolean planes(Context context) {
        return store(context).getBoolean("planes", false);
    }

    static boolean satellites(Context context) {
        return store(context).getBoolean("satellites", true);
    }

    static boolean clock(Context context) {
        return store(context).getBoolean("nixieClock", true);
    }

    /** Seconds for one lap of the wallpaper's orbit; 0 holds it still. */
    static int wallpaperLap(Context context) {
        return store(context).getInt("wallpaperLap", DEFAULT_LAP);
    }

    /** Whether the wallpaper looks from the evening side, to keep night in view. */
    static boolean terminator(Context context) {
        return store(context).getBoolean("wallpaperTerminator", true);
    }

    static int style(Context context, boolean dark) {
        return dark ? store(context).getInt("darkStyle", Look.AMBER_TEK)
                : store(context).getInt("litStyle", Look.CLASSIC);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        density = getResources().getDisplayMetrics().density;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        page.setPadding(pad, pad, pad, pad);

        heading(page, "Lit room");
        styleRow(page, "Lit room", "litStyle", false);
        heading(page, "Dark room");
        styleRow(page, "Dark room", "darkStyle", true);

        heading(page, "Which to show");
        RadioGroup which = new RadioGroup(this);
        String[] modes = {NIGHT_AUTO, NIGHT_NEVER, NIGHT_ALWAYS};
        String[] labels = {"Follow the room's light", "Always the lit-room choice",
                "Always the dark-room choice"};
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            RadioButton button = choice(which, 101 + i, labels[i]);
            button.setOnClickListener(
                    view -> store(this).edit().putString("night", mode).apply());
            if (mode.equals(nightMode(this))) {
                which.check(101 + i);
            }
        }
        page.addView(which);

        heading(page, "Screen saver motion (not the wallpaper)");
        RadioGroup motion = new RadioGroup(this);
        int[] laps = {SLOW_LAP, DEFAULT_LAP, 0};
        String[] names = {"Slow orbit, one lap in 5 minutes",
                "Quick orbit, one lap in 1 minute", "Still, under the sun"};
        for (int i = 0; i < laps.length; i++) {
            int lap = laps[i];
            RadioButton button = choice(motion, i + 1, names[i]);
            button.setOnClickListener(
                    view -> store(this).edit().putInt("lapSeconds", lap).apply());
            if (lap == lapSeconds(this)) {
                motion.check(i + 1);
            }
        }
        page.addView(motion);

        heading(page, "Screen saver clock");
        CheckBox clock = new CheckBox(this);
        clock.setText("Nixie tube clock, 24 hour");
        clock.setTextSize(17);
        clock.setMinHeight(dp(48));
        clock.setChecked(clock(this));
        clock.setOnCheckedChangeListener(
                (view, on) -> store(this).edit().putBoolean("nixieClock", on).apply());
        page.addView(clock);

        TextView note = new TextView(this);
        note.setText("On a Pixel, turn off Screen saver > Low light mode, "
                + "or its clock takes over in the dark.");
        note.setPadding(0, pad, 0, 0);
        page.addView(note);

        heading(page, "Stars");
        RadioGroup sky = new RadioGroup(this);
        int[] skies = {SKY_NONE, SKY_OLD_SCHOOL, SKY_REAL};
        String[] skyNames = {"None", "Old school, xearth's random dots",
                "Accurate, the real sky"};
        for (int i = 0; i < skies.length; i++) {
            int value = skies[i];
            RadioButton button = choice(sky, 201 + i, skyNames[i]);
            button.setOnClickListener(
                    view -> store(this).edit().putInt("stars", value).apply());
            if (value == stars(this)) {
                sky.check(201 + i);
            }
        }
        page.addView(sky);

        heading(page, "Satellites");
        CheckBox satellites = new CheckBox(this);
        satellites.setText("Show the brightest satellites");
        satellites.setTextSize(17);
        satellites.setMinHeight(dp(48));
        satellites.setChecked(satellites(this));
        page.addView(satellites);
        TextView orbits = new TextView(this);
        page.addView(orbits);
        satellites.setOnCheckedChangeListener((view, on) -> {
            store(this).edit().putBoolean("satellites", on).apply();
            describeOrbits(orbits, on);
        });
        describeOrbits(orbits, satellites(this));

        heading(page, "Satellite twinkle");
        RadioGroup ways = new RadioGroup(this);
        String[] wayNames = {"Wiggle (as in 1.4)", "Wiggle with a rare glint",
                "Energy follows brightness", "Smooth drift"};
        for (int i = 0; i < wayNames.length; i++) {
            int value = i;
            RadioButton button = choice(ways, 301 + i, wayNames[i]);
            button.setOnClickListener(
                    view -> store(this).edit().putInt("twinkle", value).apply());
            if (value == twinkle(this)) {
                ways.check(301 + i);
            }
        }
        page.addView(ways);
        TextView how = new TextView(this);
        how.setText("The glint is a nod to the old Iridium flares, timed at random. "
                + "Brightness is an estimate from radar size (CelesTrak), height and "
                + "whether the Sun is on it.");
        page.addView(how);

        CheckBox starlink = new CheckBox(this);
        starlink.setText("Show Starlink, thousands of tiny dots");
        starlink.setTextSize(17);
        starlink.setMinHeight(dp(48));
        starlink.setChecked(starlink(this));
        page.addView(starlink);
        TextView fleet = new TextView(this);
        page.addView(fleet);
        starlink.setOnCheckedChangeListener((view, on) -> {
            store(this).edit().putBoolean("starlink", on).apply();
            describeFleet(fleet, on);
        });
        describeFleet(fleet, starlink(this));

        heading(page, "Planes");
        CheckBox planes = new CheckBox(this);
        planes.setText("Show planes near your places and busy hubs");
        planes.setTextSize(17);
        planes.setMinHeight(dp(48));
        planes.setChecked(planes(this));
        page.addView(planes);
        TextView flights = new TextView(this);
        page.addView(flights);
        planes.setOnCheckedChangeListener((view, on) -> {
            store(this).edit().putBoolean("planes", on).apply();
            describeFlights(flights, on);
        });
        describeFlights(flights, planes(this));

        heading(page, "More on the globe");
        for (int i = 0; i < Layers.KEYS.length; i++) {
            int layer = i;
            CheckBox box = new CheckBox(this);
            box.setText(Layers.NAMES[i]);
            box.setTextSize(17);
            box.setMinHeight(dp(48));
            box.setChecked(store(this).getBoolean(Layers.KEYS[i], false));
            page.addView(box);
            TextView about = new TextView(this);
            about.setText(Layers.ABOUT[i]);
            page.addView(about);
            box.setOnCheckedChangeListener((view, on) -> {
                store(this).edit().putBoolean(Layers.KEYS[layer], on).apply();
                if (on) {
                    Layers.refresh(this, 1 << layer, () -> about.setText(
                            Layers.ABOUT[layer] + " " + Layers.status(this, layer)));
                }
            });
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        android.widget.Button wallpaper = new android.widget.Button(this);
        wallpaper.setText("Set as live wallpaper");
        wallpaper.setOnClickListener(v -> startActivity(new android.content.Intent(
                android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        new android.content.ComponentName(this, XearthWallpaper.class))));
        page.addView(wallpaper, 0);
        CheckBox evening = new CheckBox(this);
        evening.setText("Still wallpaper shows day and night");
        evening.setTextSize(17);
        evening.setMinHeight(dp(48));
        evening.setChecked(terminator(this));
        evening.setOnCheckedChangeListener((view, on) ->
                store(this).edit().putBoolean("wallpaperTerminator", on).apply());
        page.addView(evening, 1);
        RadioGroup wallpaperMotion = new RadioGroup(this);
        int[] wallpaperLaps = {DEFAULT_LAP, SLOW_LAP, 0};
        String[] wallpaperNames = {"Orbit, one lap in 1 minute, satellites wiggle",
                "Slow orbit, one lap in 5 minutes", "Still (Battery Saver does this too)"};
        for (int i = 0; i < wallpaperLaps.length; i++) {
            int lap = wallpaperLaps[i];
            RadioButton button = choice(wallpaperMotion, 401 + i, wallpaperNames[i]);
            button.setOnClickListener(
                    view -> store(this).edit().putInt("wallpaperLap", lap).apply());
            if (lap == wallpaperLap(this)) {
                wallpaperMotion.check(401 + i);
            }
        }
        page.addView(wallpaperMotion, 1);
        TextView motionHeading = new TextView(this);
        motionHeading.setText("Wallpaper motion (home screen)");
        motionHeading.setTextSize(20);
        page.addView(motionHeading, 1);
        scroll.addView(page);
        setContentView(scroll);
    }

    private void describeFleet(TextView into, boolean on) {
        into.setText("About 2 MB from CelesTrak, at most every 12 hours, and "
                + "only while this is on.");
        if (on) {
            Satellites.STARLINK.refresh(this, () -> into.setText(
                    "Starlink orbits from CelesTrak. "
                            + Satellites.STARLINK.status(this)));
        }
    }

    private void describeFlights(TextView into, boolean on) {
        into.setText("Uses the internet: positions come from adsb.lol, within "
                + "about 460 km of your places and ten busy cities, every 20 "
                + "minutes, and only while this is on. Not the whole world.");
        if (on) {
            Planes.refresh(this, () -> into.setText(
                    "Planes from adsb.lol (ODbL). " + Planes.status(this)));
        }
    }

    private void describeOrbits(TextView into, boolean on) {
        into.setText("Uses the internet: orbits come from CelesTrak, at most "
                + "every 6 hours, and only while this is on.");
        if (on) {
            Satellites.BRIGHT.refresh(this, () -> into.setText(
                    "Orbits from CelesTrak. " + Satellites.BRIGHT.status(this)));
        }
    }

    @Override
    protected void onDestroy() {
        pictures.shutdownNow();
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    /** Four small pictures, each drawn by the renderer itself. */
    private void styleRow(LinearLayout page, String room, String key, boolean dim) {
        LinearLayout row = new LinearLayout(this);
        LinearLayout[] cells = new LinearLayout[Look.NAMES.length];
        int chosen = style(this, dim);
        for (int i = 0; i < cells.length; i++) {
            int style = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setPadding(dp(3), dp(3), dp(3), dp(3));
            cell.setContentDescription(room + ": " + Look.NAMES[i]);
            cell.setClickable(true);
            cell.setFocusable(true);
            ImageView picture = new ImageView(this);
            picture.setAdjustViewBounds(true);
            picture.setBackgroundColor(0xff000000);
            TextView name = new TextView(this);
            name.setText(Look.NAMES[i]);
            name.setTextSize(12);
            name.setGravity(Gravity.CENTER);
            name.setLines(2);
            cell.addView(picture, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(80)));
            cell.addView(name);
            cells[i] = cell;
            cell.setOnClickListener(view -> {
                store(this).edit().putInt(key, style).apply();
                mark(cells, style);
            });
            row.addView(cell, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            pictures.execute(() -> {
                Bitmap bitmap = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888);
                if (Renderer.render(bitmap, false, 25, -85, 1, 1990,
                        new double[0], new double[0], new String[0], style, dim, -1,
                        SKY_OLD_SCHOOL, false, false, false, 0, null)) {
                    runOnUiThread(() -> picture.setImageBitmap(bitmap));
                }
            });
        }
        mark(cells, chosen);
        page.addView(row);
    }

    private void mark(LinearLayout[] cells, int chosen) {
        for (int i = 0; i < cells.length; i++) {
            GradientDrawable border = new GradientDrawable();
            border.setCornerRadius(dp(6));
            border.setStroke(dp(2), i == chosen ? 0xff8ab4f8 : 0x00000000);
            cells[i].setBackground(border);
            cells[i].setSelected(i == chosen);
        }
    }

    private void heading(LinearLayout into, String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextSize(20);
        heading.setPadding(0, dp(14), 0, dp(6));
        into.addView(heading);
    }

    private RadioButton choice(RadioGroup into, int id, String text) {
        RadioButton button = new RadioButton(this);
        button.setId(id);
        button.setText(text);
        button.setTextSize(17);
        button.setMinHeight(dp(48));
        into.addView(button);
        return button;
    }
}
