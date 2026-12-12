package com.angrydino.motiongraphics.model;

import java.util.Locale;

/** Easing curves applied to normalized animation progress (0..1). */
public enum Easing {
    LINEAR("linear"),
    EASE_IN("ease_in"),
    EASE_OUT("ease_out"),
    EASE_IN_OUT("ease_in_out");

    private final String jsonName;

    Easing(String jsonName) {
        this.jsonName = jsonName;
    }

    public String jsonName() {
        return jsonName;
    }

    public static Easing fromJson(String name) {
        if (name == null) {
            return LINEAR;
        }
        String n = name.trim().toLowerCase(Locale.US).replace('-', '_');
        if ("easein".equals(n)) {
            return EASE_IN;
        }
        if ("easeout".equals(n)) {
            return EASE_OUT;
        }
        if ("easeinout".equals(n)) {
            return EASE_IN_OUT;
        }
        for (Easing e : values()) {
            if (e.jsonName.equals(n)) {
                return e;
            }
        }
        return null;
    }

    /** Maps linear progress t (clamped to 0..1) through the curve (cubic). */
    public double apply(double t) {
        if (t <= 0) {
            return 0;
        }
        if (t >= 1) {
            return 1;
        }
        switch (this) {
            case EASE_IN:
                return t * t * t;
            case EASE_OUT: {
                double u = 1 - t;
                return 1 - u * u * u;
            }
            case EASE_IN_OUT:
                if (t < 0.5) {
                    return 4 * t * t * t;
                } else {
                    double u = -2 * t + 2;
                    return 1 - (u * u * u) / 2;
                }
            case LINEAR:
            default:
                return t;
        }
    }
}
