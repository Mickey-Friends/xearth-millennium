package io.github.mickey_friends.xearth;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.RadioButton;
import android.widget.RadioGroup;

/** How the screen saver moves. */
public final class SaverSettings extends Activity {
    private static final int DEFAULT_LAP = 300;

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("saver", Context.MODE_PRIVATE);
    }

    static int lapSeconds(Context context) {
        return store(context).getInt("lapSeconds", DEFAULT_LAP);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        float density = getResources().getDisplayMetrics().density;
        RadioGroup group = new RadioGroup(this);
        int pad = Math.round(24 * density);
        group.setPadding(pad, pad, pad, pad);
        group.setFitsSystemWindows(true);
        int[] laps = {DEFAULT_LAP, 60, 0};
        String[] names = {"Slow orbit, one lap in 5 minutes",
                "Quick orbit, one lap in 1 minute", "Still, under the sun"};
        for (int i = 0; i < laps.length; i++) {
            int lap = laps[i];
            RadioButton button = new RadioButton(this);
            button.setId(i + 1);
            button.setText(names[i]);
            button.setTextSize(18);
            button.setMinHeight(Math.round(56 * density));
            button.setOnClickListener(
                    view -> store(this).edit().putInt("lapSeconds", lap).apply());
            group.addView(button);
            if (lap == lapSeconds(this)) {
                group.check(i + 1);
            }
        }
        setContentView(group);
    }
}
