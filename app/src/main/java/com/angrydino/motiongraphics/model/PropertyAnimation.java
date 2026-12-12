package com.angrydino.motiongraphics.model;

/**
 * A single tween of one element property inside its scene.
 * Numeric properties use from/to; color properties use fromColor/toColor.
 */
public final class PropertyAnimation {

    public String property;
    public double from;
    public double to;
    public int fromColor;
    public int toColor;
    /** Seconds from the start of the scene. */
    public double start;
    /** Length in seconds; always greater than zero after validation. */
    public double duration;
    public Easing easing = Easing.LINEAR;

    public boolean isColor() {
        return AnimatableProperty.isColor(property);
    }

    public double end() {
        return start + duration;
    }

    public PropertyAnimation copy() {
        PropertyAnimation a = new PropertyAnimation();
        a.property = property;
        a.from = from;
        a.to = to;
        a.fromColor = fromColor;
        a.toColor = toColor;
        a.start = start;
        a.duration = duration;
        a.easing = easing;
        return a;
    }
}
