package io.github.mickey_friends.xearth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads latitude and longitude as people write them: signed decimals,
 * hemisphere letters before or after, degrees with minutes and seconds, or a
 * geo: link. Returns {latitude, longitude}, or null for anything else.
 */
final class Coordinates {
    private static final Pattern TOKEN = Pattern.compile("[NSEW]|[-+]?\\d+(?:\\.\\d+)?|\\S");

    static double[] parse(String text) {
        String s = text.trim().toUpperCase(Locale.ROOT);
        if (s.startsWith("GEO:")) {
            s = s.substring(4).split("[?;]", 2)[0];
        }
        // Degree, minute and second marks and separators only divide numbers.
        s = s.replaceAll("[\u00b0\u00ba'\"\u2032\u2033\u2019\u201d,;/:()]", " ")
                .replace('\u2212', '-');

        List<String> tokens = new ArrayList<>();
        int letters = 0;
        for (Matcher m = TOKEN.matcher(s); m.find(); ) {
            String t = m.group();
            if (t.matches("[NSEW]")) {
                letters++;
            } else if (!t.matches("[-+]?\\d+(\\.\\d+)?")) {
                return null;
            }
            tokens.add(t);
        }

        if (letters == 0) {
            int n = tokens.size();
            if (n != 2 && n != 4 && n != 6) {
                return null;
            }
            Double lat = angle(tokens.subList(0, n / 2));
            Double lon = angle(tokens.subList(n / 2, n));
            return checked(lat, lon);
        }
        if (letters != 2) {
            return null;
        }

        boolean prefix = isLetter(tokens.get(0));
        Double lat = null;
        Double lon = null;
        List<String> numbers = new ArrayList<>();
        char pending = 0;
        for (int i = 0; i <= tokens.size(); i++) {
            String t = i < tokens.size() ? tokens.get(i) : null;
            boolean letter = t != null && isLetter(t);
            boolean closes = prefix ? (letter || t == null) && pending != 0 : letter;
            if (closes) {
                char hemisphere = prefix ? pending : t.charAt(0);
                Double value = angle(numbers);
                if (value == null || value < 0) {
                    return null;
                }
                if (hemisphere == 'S' || hemisphere == 'W') {
                    value = -value;
                }
                if ((hemisphere == 'N' || hemisphere == 'S') && lat == null) {
                    lat = value;
                } else if ((hemisphere == 'E' || hemisphere == 'W') && lon == null) {
                    lon = value;
                } else {
                    return null;
                }
                numbers = new ArrayList<>();
            }
            if (letter) {
                pending = t.charAt(0);
            } else if (t != null) {
                numbers.add(t);
            }
        }
        return numbers.isEmpty() ? checked(lat, lon) : null;
    }

    private static boolean isLetter(String token) {
        return token.length() == 1 && "NSEW".indexOf(token.charAt(0)) >= 0;
    }

    /** Degrees, optionally followed by minutes and seconds. */
    private static Double angle(List<String> parts) {
        if (parts.isEmpty() || parts.size() > 3) {
            return null;
        }
        double value = Math.abs(Double.parseDouble(parts.get(0)));
        double unit = 1;
        for (int i = 1; i < parts.size(); i++) {
            String part = parts.get(i);
            double next = Double.parseDouble(part);
            if (part.startsWith("-") || part.startsWith("+") || next >= 60) {
                return null;
            }
            unit /= 60;
            value += next * unit;
        }
        return parts.get(0).startsWith("-") ? -value : value;
    }

    private static double[] checked(Double lat, Double lon) {
        if (lat == null || lon == null || Math.abs(lat) > 90 || Math.abs(lon) > 180) {
            return null;
        }
        return new double[] {lat, lon};
    }

    private Coordinates() {
    }
}
