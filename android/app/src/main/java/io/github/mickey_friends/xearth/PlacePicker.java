package io.github.mickey_friends.xearth;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A search box over the offline gazetteer that also takes coordinates. */
final class PlacePicker {
    interface Listener {
        void picked(String label, double latitude, double longitude);
    }

    private static final ExecutorService SEARCH = Executors.newSingleThreadExecutor();
    private static Places places;

    private final Activity activity;
    private final Listener listener;
    private final List<Choice> choices = new ArrayList<>();
    private int latest;

    private static final class Choice {
        final String title;
        final String label;
        final double latitude;
        final double longitude;

        Choice(String title, String label, double latitude, double longitude) {
            this.title = title;
            this.label = label;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    PlacePicker(Activity activity, Listener listener) {
        this.activity = activity;
        this.listener = listener;
    }

    void show() {
        EditText query = new EditText(activity);
        query.setHint("City name or coordinates");
        query.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        TextView status = new TextView(activity);
        ListView list = new ListView(activity);
        ArrayAdapter<Choice> adapter =
                new ArrayAdapter<>(activity, android.R.layout.simple_list_item_1, choices);
        list.setAdapter(adapter);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad / 2, pad, 0);
        content.addView(query);
        content.addView(status);
        content.addView(list);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Add a place")
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            Choice c = choices.get(position);
            dialog.dismiss();
            listener.picked(c.label, c.latitude, c.longitude);
        });
        query.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                search(text.toString(), adapter, status);
            }
        });
        dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        query.requestFocus();
    }

    private void search(String text, ArrayAdapter<Choice> adapter, TextView status) {
        int request = ++latest;
        double[] point = Coordinates.parse(text);
        if (point != null) {
            String label = String.format(Locale.US, "%.2f %s %.2f %s",
                    Math.abs(point[0]), point[0] < 0 ? "S" : "N",
                    Math.abs(point[1]), point[1] < 0 ? "W" : "E");
            choices.clear();
            choices.add(new Choice("Go to " + label, label, point[0], point[1]));
            status.setText("");
            adapter.notifyDataSetChanged();
            return;
        }
        SEARCH.execute(() -> {
            List<Choice> found = new ArrayList<>();
            try {
                if (places == null) {
                    try (InputStream in = activity.getAssets().open("places.tsv")) {
                        places = new Places(in);
                    }
                }
                for (Places.Place p : places.search(text, 30)) {
                    found.add(new Choice(p.title, p.label, p.latitude, p.longitude));
                }
            } catch (IOException e) {
                // Leaves the list empty; coordinates still work.
            }
            activity.runOnUiThread(() -> {
                if (request != latest) {
                    return;
                }
                choices.clear();
                choices.addAll(found);
                status.setText(found.isEmpty() && text.trim().length() > 1
                        ? "No match. Try a larger town nearby, or coordinates." : "");
                adapter.notifyDataSetChanged();
            });
        });
    }
}
