package io.github.mickey_friends.xearth;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

/** The places added by hand, shown by both the viewer and the screen saver. */
final class MyPlaces {
    private static final int MOST = 24;

    double[] latitudes = new double[0];
    double[] longitudes = new double[0];
    String[] labels = new String[0];

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("places", Context.MODE_PRIVATE);
    }

    static MyPlaces load(Context context) {
        MyPlaces result = new MyPlaces();
        try {
            JSONArray saved = new JSONArray(store(context).getString("places", "[]"));
            int n = saved.length();
            double[] lat = new double[n];
            double[] lon = new double[n];
            String[] label = new String[n];
            for (int i = 0; i < n; i++) {
                JSONArray place = saved.getJSONArray(i);
                label[i] = place.getString(0);
                lat[i] = place.getDouble(1);
                lon[i] = place.getDouble(2);
            }
            result.latitudes = lat;
            result.longitudes = lon;
            result.labels = label;
        } catch (JSONException e) {
            // Unreadable preferences only cost the added places.
        }
        return result;
    }

    static void add(Context context, String label, double latitude, double longitude) {
        MyPlaces old = load(context);
        JSONArray next = new JSONArray();
        try {
            // The oldest makes room; adding a place again moves it to the end.
            for (int i = Math.max(0, old.labels.length - MOST + 1); i < old.labels.length; i++) {
                if (!old.labels[i].equals(label) || old.latitudes[i] != latitude
                        || old.longitudes[i] != longitude) {
                    next.put(new JSONArray().put(old.labels[i])
                            .put(old.latitudes[i]).put(old.longitudes[i]));
                }
            }
            next.put(new JSONArray().put(label).put(latitude).put(longitude));
        } catch (JSONException e) {
            return;
        }
        store(context).edit().putString("places", next.toString()).apply();
    }

    static void clear(Context context) {
        store(context).edit().remove("places").apply();
    }
}
