package io.github.mickey_friends.xearth;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** How the screen saver moves, and when it dims. */
public final class SaverSettings extends Activity {
    private static final int DEFAULT_LAP = 300;

    static final String NIGHT_AUTO = "auto";
    static final String NIGHT_ALWAYS = "always";
    static final String NIGHT_NEVER = "never";

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("saver", Context.MODE_PRIVATE);
    }

    static int lapSeconds(Context context) {
        return store(context).getInt("lapSeconds", DEFAULT_LAP);
    }

    static String nightMode(Context context) {
        return store(context).getString("night", NIGHT_AUTO);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        float density = getResources().getDisplayMetrics().density;
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * density);
        group.setPadding(pad, pad, pad, pad);
        heading(group, "Motion", density);
        RadioGroup motion = new RadioGroup(this);
        int[] laps = {DEFAULT_LAP, 60, 0};
        String[] names = {"Slow orbit, one lap in 5 minutes",
                "Quick orbit, one lap in 1 minute", "Still, under the sun"};
        for (int i = 0; i < laps.length; i++) {
            int lap = laps[i];
            RadioButton button = choice(motion, i + 1, names[i], density);
            button.setOnClickListener(
                    view -> store(this).edit().putInt("lapSeconds", lap).apply());
            if (lap == lapSeconds(this)) {
                motion.check(i + 1);
            }
        }
        group.addView(motion);
        heading(group, "Night look (dim amber)", density);
        String[] modes = {NIGHT_AUTO, NIGHT_ALWAYS, NIGHT_NEVER};
        String[] labels = {"When the room is dark", "Always", "Never"};
        RadioGroup night = new RadioGroup(this);
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            RadioButton button = choice(night, 101 + i, labels[i], density);
            button.setOnClickListener(
                    view -> store(this).edit().putString("night", mode).apply());
            if (mode.equals(nightMode(this))) {
                night.check(101 + i);
            }
        }
        group.addView(night);
        TextView note = new TextView(this);
        note.setText("On a Pixel, turn off Screen saver > Low light mode, "
                + "or its clock takes over in the dark.");
        note.setPadding(0, pad / 2, 0, 0);
        group.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(group);
        setContentView(scroll);
    }

    private void heading(LinearLayout into, String text, float density) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextSize(20);
        heading.setPadding(0, Math.round(16 * density), 0, Math.round(8 * density));
        into.addView(heading);
    }

    private RadioButton choice(RadioGroup into, int id, String text, float density) {
        RadioButton button = new RadioButton(this);
        button.setId(id);
        button.setText(text);
        button.setTextSize(18);
        button.setMinHeight(Math.round(52 * density));
        into.addView(button);
        return button;
    }
}
