package com.angrydino.motiongraphics.engine;

import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Colors;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.PropertyAnimation;

import java.util.List;

/**
 * Resolves an element's animated properties at a scene-local time.
 *
 * <p>Rules for one property with several animations (they are evaluated in start order):
 * before the first animation starts the property holds that animation's "from" value; inside an
 * animation it is interpolated with the animation's easing; between and after animations it holds
 * the last finished animation's "to" value. Properties without animations keep the base value.
 */
public final class AnimationEvaluator {

    private AnimationEvaluator() {
    }

    /** Fills {@code out} with the element's values at time t (seconds from scene start). */
    public static void evaluate(Element e, double t, ElementState out) {
        out.x = e.x;
        out.y = e.y;
        out.scale = e.scale;
        out.rotation = e.rotation;
        out.opacity = e.opacity;
        out.width = e.width;
        out.height = e.height;
        out.radius = e.radius;
        out.strokeWidth = e.strokeWidth;
        out.fill = e.fill;
        out.stroke = e.stroke;
        if (e.animations.isEmpty()) {
            return;
        }
        out.x = number(e.animations, AnimatableProperty.X, t, out.x);
        out.y = number(e.animations, AnimatableProperty.Y, t, out.y);
        out.scale = number(e.animations, AnimatableProperty.SCALE, t, out.scale);
        out.rotation = number(e.animations, AnimatableProperty.ROTATION, t, out.rotation);
        out.opacity = clamp01(number(e.animations, AnimatableProperty.OPACITY, t, out.opacity));
        out.width = Math.max(0, number(e.animations, AnimatableProperty.WIDTH, t, out.width));
        out.height = Math.max(0, number(e.animations, AnimatableProperty.HEIGHT, t, out.height));
        out.radius = Math.max(0, number(e.animations, AnimatableProperty.RADIUS, t, out.radius));
        out.strokeWidth = Math.max(0, number(e.animations, AnimatableProperty.STROKE_WIDTH, t, out.strokeWidth));
        out.fill = color(e.animations, AnimatableProperty.FILL, t, out.fill);
        out.stroke = color(e.animations, AnimatableProperty.STROKE, t, out.stroke);
    }

    /** Value of a numeric property at time t, or {@code base} if it is never animated. */
    public static double number(List<PropertyAnimation> anims, String property, double t, double base) {
        PropertyAnimation active = null;
        PropertyAnimation lastFinished = null;
        PropertyAnimation first = null;
        for (int i = 0; i < anims.size(); i++) {
            PropertyAnimation a = anims.get(i);
            if (!property.equals(a.property)) {
                continue;
            }
            if (first == null || a.start < first.start) {
                first = a;
            }
            if (t >= a.start && t <= a.end()) {
                if (active == null || a.start >= active.start) {
                    active = a;
                }
            } else if (t > a.end()) {
                if (lastFinished == null || a.end() >= lastFinished.end()) {
                    lastFinished = a;
                }
            }
        }
        if (active != null) {
            double p = active.easing.apply(progress(active, t));
            return active.from + (active.to - active.from) * p;
        }
        if (lastFinished != null) {
            return lastFinished.to;
        }
        if (first != null) {
            return first.from;
        }
        return base;
    }

    /** Value of a color property at time t, or {@code base} if it is never animated. */
    public static int color(List<PropertyAnimation> anims, String property, double t, int base) {
        PropertyAnimation active = null;
        PropertyAnimation lastFinished = null;
        PropertyAnimation first = null;
        for (int i = 0; i < anims.size(); i++) {
            PropertyAnimation a = anims.get(i);
            if (!property.equals(a.property)) {
                continue;
            }
            if (first == null || a.start < first.start) {
                first = a;
            }
            if (t >= a.start && t <= a.end()) {
                if (active == null || a.start >= active.start) {
                    active = a;
                }
            } else if (t > a.end()) {
                if (lastFinished == null || a.end() >= lastFinished.end()) {
                    lastFinished = a;
                }
            }
        }
        if (active != null) {
            return Colors.lerp(active.fromColor, active.toColor, active.easing.apply(progress(active, t)));
        }
        if (lastFinished != null) {
            return lastFinished.toColor;
        }
        if (first != null) {
            return first.fromColor;
        }
        return base;
    }

    private static double progress(PropertyAnimation a, double t) {
        if (a.duration <= 0) {
            return 1;
        }
        return (t - a.start) / a.duration;
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}
