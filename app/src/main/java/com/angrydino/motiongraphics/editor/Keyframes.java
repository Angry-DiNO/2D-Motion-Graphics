package com.angrydino.motiongraphics.editor;

import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Easing;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.PropertyAnimation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Keyframe view of the tween-based animation model.
 *
 * <p>The project file stores animations as tweens (from, to, start, duration). The editor works
 * with keyframes: points in time with a value. Converting between the two is lossless for chains
 * of back-to-back tweens, which is what the editor itself writes. A hand-written file with a gap
 * between two tweens whose values differ is turned into a smooth transition across the gap the
 * first time that property is edited in the editor.
 */
public final class Keyframes {

    /** Keys closer than this (seconds) are treated as the same key. */
    public static final double MIN_GAP = 0.001;

    public static final class Key {
        public double time;
        public double value;
        public int color;
        /** Easing of the segment that arrives at this key (ignored on the first key). */
        public Easing easing = Easing.LINEAR;
    }

    private Keyframes() {
    }

    public static boolean isAnimated(Element e, String property) {
        for (PropertyAnimation a : e.animations) {
            if (property.equals(a.property)) {
                return true;
            }
        }
        return false;
    }

    /** Keys of one property in time order. Empty when the property is not animated. */
    public static List<Key> keysOf(Element e, String property) {
        List<PropertyAnimation> tweens = new ArrayList<PropertyAnimation>();
        for (PropertyAnimation a : e.animations) {
            if (property.equals(a.property)) {
                tweens.add(a);
            }
        }
        Collections.sort(tweens, new Comparator<PropertyAnimation>() {
            @Override
            public int compare(PropertyAnimation a, PropertyAnimation b) {
                return a.start < b.start ? -1 : (a.start > b.start ? 1 : 0);
            }
        });
        List<Key> keys = new ArrayList<Key>();
        for (PropertyAnimation a : tweens) {
            Key last = keys.isEmpty() ? null : keys.get(keys.size() - 1);
            if (last == null || a.start - last.time > MIN_GAP) {
                Key k = new Key();
                k.time = a.start;
                k.value = a.from;
                k.color = a.fromColor;
                keys.add(k);
            }
            Key end = new Key();
            end.time = a.end();
            end.value = a.to;
            end.color = a.toColor;
            end.easing = a.easing;
            Key prev = keys.get(keys.size() - 1);
            if (end.time - prev.time > MIN_GAP) {
                keys.add(end);
            } else {
                prev.value = end.value;
                prev.color = end.color;
            }
        }
        return keys;
    }

    /** Key times for every animated property of the element, sorted and de-duplicated. */
    public static List<Double> allKeyTimes(Element e) {
        List<Double> times = new ArrayList<Double>();
        List<String> done = new ArrayList<String>();
        for (PropertyAnimation a : e.animations) {
            if (done.contains(a.property)) {
                continue;
            }
            done.add(a.property);
            for (Key k : keysOf(e, a.property)) {
                addUnique(times, k.time);
            }
        }
        Collections.sort(times);
        return times;
    }

    private static void addUnique(List<Double> times, double t) {
        for (Double d : times) {
            if (Math.abs(d - t) <= MIN_GAP) {
                return;
            }
        }
        times.add(t);
    }

    public static boolean hasKeyAt(Element e, String property, double time, double tolerance) {
        for (Key k : keysOf(e, property)) {
            if (Math.abs(k.time - time) <= tolerance) {
                return true;
            }
        }
        return false;
    }

    /**
     * Sets the numeric property to {@code value} at {@code time}. If the property is not animated
     * and time is 0 this just changes the base value. If it is not animated and time is later, an
     * animation from the current base value to the new value is created.
     */
    public static void setNumberKey(Element e, String property, double time, double value,
                                    Easing easing, double tolerance) {
        List<Key> keys = keysOf(e, property);
        if (keys.isEmpty()) {
            if (time <= tolerance) {
                setBase(e, property, value);
                return;
            }
            Key first = new Key();
            first.time = 0;
            first.value = getBase(e, property);
            keys.add(first);
        }
        removeNear(keys, time, tolerance);
        Key k = new Key();
        k.time = Math.max(0, time);
        k.value = value;
        k.easing = easing == null ? Easing.EASE_IN_OUT : easing;
        keys.add(k);
        rebuild(e, property, keys);
    }

    public static void setColorKey(Element e, String property, double time, int color,
                                   Easing easing, double tolerance) {
        List<Key> keys = keysOf(e, property);
        if (keys.isEmpty()) {
            if (time <= tolerance) {
                setBaseColor(e, property, color);
                return;
            }
            Key first = new Key();
            first.time = 0;
            first.color = getBaseColor(e, property);
            keys.add(first);
        }
        removeNear(keys, time, tolerance);
        Key k = new Key();
        k.time = Math.max(0, time);
        k.color = color;
        k.easing = easing == null ? Easing.EASE_IN_OUT : easing;
        keys.add(k);
        rebuild(e, property, keys);
    }

    /**
     * Removes the key at {@code time}. The property keeps the value it had there when only one key
     * would remain; with no keys left the property returns to its base value.
     *
     * @return true if a key was removed
     */
    public static boolean removeKeyAt(Element e, String property, double time, double tolerance) {
        List<Key> keys = keysOf(e, property);
        int before = keys.size();
        removeNear(keys, time, tolerance);
        if (keys.size() == before) {
            return false;
        }
        rebuild(e, property, keys);
        return true;
    }

    private static void removeNear(List<Key> keys, double time, double tolerance) {
        for (int i = keys.size() - 1; i >= 0; i--) {
            if (Math.abs(keys.get(i).time - time) <= Math.max(tolerance, MIN_GAP)) {
                keys.remove(i);
            }
        }
    }

    /** Replaces the property's tweens with a chain through the given keys. */
    static void rebuild(Element e, String property, List<Key> keys) {
        for (int i = e.animations.size() - 1; i >= 0; i--) {
            if (property.equals(e.animations.get(i).property)) {
                e.animations.remove(i);
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        Collections.sort(keys, new Comparator<Key>() {
            @Override
            public int compare(Key a, Key b) {
                return a.time < b.time ? -1 : (a.time > b.time ? 1 : 0);
            }
        });
        boolean color = AnimatableProperty.isColor(property);
        Key first = keys.get(0);
        if (color) {
            setBaseColor(e, property, first.color);
        } else {
            setBase(e, property, first.value);
        }
        if (keys.size() == 1) {
            return;
        }
        for (int i = 0; i + 1 < keys.size(); i++) {
            Key a = keys.get(i);
            Key b = keys.get(i + 1);
            PropertyAnimation t = new PropertyAnimation();
            t.property = property;
            t.start = a.time;
            t.duration = Math.max(MIN_GAP, b.time - a.time);
            t.easing = b.easing;
            t.from = a.value;
            t.to = b.value;
            t.fromColor = a.color;
            t.toColor = b.color;
            e.animations.add(t);
        }
    }

    public static double getBase(Element e, String p) {
        if (AnimatableProperty.X.equals(p)) {
            return e.x;
        }
        if (AnimatableProperty.Y.equals(p)) {
            return e.y;
        }
        if (AnimatableProperty.SCALE.equals(p)) {
            return e.scale;
        }
        if (AnimatableProperty.ROTATION.equals(p)) {
            return e.rotation;
        }
        if (AnimatableProperty.OPACITY.equals(p)) {
            return e.opacity;
        }
        if (AnimatableProperty.WIDTH.equals(p)) {
            return e.width;
        }
        if (AnimatableProperty.HEIGHT.equals(p)) {
            return e.height;
        }
        if (AnimatableProperty.RADIUS.equals(p)) {
            return e.radius;
        }
        if (AnimatableProperty.STROKE_WIDTH.equals(p)) {
            return e.strokeWidth;
        }
        throw new IllegalArgumentException("Not a numeric property: " + p);
    }

    public static void setBase(Element e, String p, double v) {
        if (AnimatableProperty.X.equals(p)) {
            e.x = v;
        } else if (AnimatableProperty.Y.equals(p)) {
            e.y = v;
        } else if (AnimatableProperty.SCALE.equals(p)) {
            e.scale = v;
        } else if (AnimatableProperty.ROTATION.equals(p)) {
            e.rotation = v;
        } else if (AnimatableProperty.OPACITY.equals(p)) {
            e.opacity = v;
        } else if (AnimatableProperty.WIDTH.equals(p)) {
            e.width = v;
        } else if (AnimatableProperty.HEIGHT.equals(p)) {
            e.height = v;
        } else if (AnimatableProperty.RADIUS.equals(p)) {
            e.radius = v;
        } else if (AnimatableProperty.STROKE_WIDTH.equals(p)) {
            e.strokeWidth = v;
        } else {
            throw new IllegalArgumentException("Not a numeric property: " + p);
        }
    }

    public static int getBaseColor(Element e, String p) {
        if (AnimatableProperty.FILL.equals(p)) {
            return e.fill;
        }
        if (AnimatableProperty.STROKE.equals(p)) {
            return e.stroke;
        }
        throw new IllegalArgumentException("Not a color property: " + p);
    }

    public static void setBaseColor(Element e, String p, int c) {
        if (AnimatableProperty.FILL.equals(p)) {
            e.fill = c;
        } else if (AnimatableProperty.STROKE.equals(p)) {
            e.stroke = c;
        } else {
            throw new IllegalArgumentException("Not a color property: " + p);
        }
    }
}
