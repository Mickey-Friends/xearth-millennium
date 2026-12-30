package io.github.mickey_friends.xearth;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Offline search by name. The file lists the largest places first. */
final class Places {
    static final class Place {
        final String title;
        /** ASCII, for the globe's bitmap font. */
        final String label;
        final double latitude;
        final double longitude;
        private final String name;
        private final String ascii;
        private final String[] within;

        private Place(String[] f) {
            title = f[0] + (f[2].isEmpty() || f[2].equals(f[0]) ? "" : ", " + f[2])
                    + ", " + f[4];
            label = f[1];
            latitude = Double.parseDouble(f[5]);
            longitude = Double.parseDouble(f[6]);
            name = fold(f[0]);
            ascii = fold(f[1]);
            within = new String[] {fold(f[2]), fold(f[3]), fold(f[4])};
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private final List<Place> places = new ArrayList<>();

    Places(InputStream in) throws IOException {
        BufferedReader lines =
                new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String line; (line = lines.readLine()) != null; ) {
            places.add(new Place(line.split("\t", -1)));
        }
    }

    private static final Pattern MARKS = Pattern.compile("\\p{M}");

    /** Lower case without accents. Most names are ASCII and skip the slow part. */
    private static String fold(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) {
                s = MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
                break;
            }
        }
        return s.toLowerCase(Locale.ROOT).trim();
    }

    /**
     * Places whose name starts with the query, exact names first. Text after a
     * comma narrows by region, state code or country: "Portland, OR".
     */
    List<Place> search(String query, int limit) {
        String[] parts = fold(query).split(",");
        List<Place> exact = new ArrayList<>();
        List<Place> starting = new ArrayList<>();
        if (parts.length == 0 || parts[0].trim().length() < 2) {
            return exact;
        }
        String wanted = parts[0].trim();
        for (Place p : places) {
            if (!p.name.startsWith(wanted) && !p.ascii.startsWith(wanted)) {
                continue;
            }
            if (!matches(p, parts)) {
                continue;
            }
            if (p.name.equals(wanted) || p.ascii.equals(wanted)) {
                exact.add(p);
            } else if (starting.size() < limit) {
                starting.add(p);
            }
            if (exact.size() >= limit) {
                break;
            }
        }
        exact.addAll(starting);
        return exact.size() > limit ? exact.subList(0, limit) : exact;
    }

    private static boolean matches(Place place, String[] parts) {
        for (int i = 1; i < parts.length; i++) {
            String part = parts[i].trim();
            boolean found = part.isEmpty();
            for (String area : place.within) {
                found |= !part.isEmpty() && area.startsWith(part);
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }
}
