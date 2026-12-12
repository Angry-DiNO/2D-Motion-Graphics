package com.angrydino.motiongraphics.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The closed set of properties an animation may target. AI output is checked against this list. */
public final class AnimatableProperty {

    public static final String X = "x";
    public static final String Y = "y";
    public static final String SCALE = "scale";
    public static final String ROTATION = "rotation";
    public static final String OPACITY = "opacity";
    public static final String WIDTH = "width";
    public static final String HEIGHT = "height";
    public static final String RADIUS = "radius";
    public static final String STROKE_WIDTH = "strokeWidth";
    public static final String FILL = "fill";
    public static final String STROKE = "stroke";

    public static final List<String> NUMERIC = Collections.unmodifiableList(Arrays.asList(
            X, Y, SCALE, ROTATION, OPACITY, WIDTH, HEIGHT, RADIUS, STROKE_WIDTH));
    public static final List<String> COLOR = Collections.unmodifiableList(Arrays.asList(FILL, STROKE));

    private AnimatableProperty() {
    }

    public static boolean isSupported(String p) {
        return NUMERIC.contains(p) || COLOR.contains(p);
    }

    public static boolean isColor(String p) {
        return COLOR.contains(p);
    }
}
