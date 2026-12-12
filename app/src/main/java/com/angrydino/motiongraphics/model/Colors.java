package com.angrydino.motiongraphics.model;

import java.util.Locale;

/** Color helpers that do not depend on android.graphics, so they can be unit tested. */
public final class Colors {

    private Colors() {
    }

    /**
     * Parses "#RGB", "#RRGGBB" or "#AARRGGBB" into an ARGB int.
     *
     * @throws IllegalArgumentException if the string is not a supported color
     */
    public static int parse(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Color is missing");
        }
        String s = value.trim();
        if (!s.startsWith("#")) {
            throw new IllegalArgumentException("Color must start with #: " + value);
        }
        String hex = s.substring(1);
        if (hex.length() == 3) {
            StringBuilder b = new StringBuilder(6);
            for (int i = 0; i < 3; i++) {
                b.append(hex.charAt(i)).append(hex.charAt(i));
            }
            hex = b.toString();
        }
        if (hex.length() != 6 && hex.length() != 8) {
            throw new IllegalArgumentException("Color must be #RGB, #RRGGBB or #AARRGGBB: " + value);
        }
        long parsed;
        try {
            parsed = Long.parseLong(hex, 16);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Color has invalid hex digits: " + value);
        }
        if (hex.length() == 6) {
            parsed |= 0xFF000000L;
        }
        return (int) parsed;
    }

    public static boolean isValid(String value) {
        try {
            parse(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Formats as #RRGGBB when opaque, otherwise #AARRGGBB. */
    public static String toHex(int argb) {
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha == 0xFF) {
            return String.format(Locale.US, "#%06X", argb & 0xFFFFFF);
        }
        return String.format(Locale.US, "#%08X", argb);
    }

    /** Linear interpolation of each ARGB channel. */
    public static int lerp(int from, int to, double t) {
        if (t <= 0) {
            return from;
        }
        if (t >= 1) {
            return to;
        }
        int a = lerpChannel((from >>> 24) & 0xFF, (to >>> 24) & 0xFF, t);
        int r = lerpChannel((from >> 16) & 0xFF, (to >> 16) & 0xFF, t);
        int g = lerpChannel((from >> 8) & 0xFF, (to >> 8) & 0xFF, t);
        int b = lerpChannel(from & 0xFF, to & 0xFF, t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Multiplies the color's alpha by factor (0..1). */
    public static int withAlphaFactor(int argb, double factor) {
        if (factor >= 1) {
            return argb;
        }
        int a = (argb >>> 24) & 0xFF;
        int na = (int) Math.round(a * Math.max(0, factor));
        return (na << 24) | (argb & 0xFFFFFF);
    }

    private static int lerpChannel(int a, int b, double t) {
        return (int) Math.round(a + (b - a) * t);
    }
}
