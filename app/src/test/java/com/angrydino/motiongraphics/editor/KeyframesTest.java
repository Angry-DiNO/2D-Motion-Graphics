package com.angrydino.motiongraphics.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.angrydino.motiongraphics.engine.AnimationEvaluator;
import com.angrydino.motiongraphics.engine.ElementState;
import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Easing;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;

import java.util.List;

import org.junit.Test;

public class KeyframesTest {

    private static Element circle() {
        Element e = new Element();
        e.type = ElementType.CIRCLE;
        e.x = 100;
        return e;
    }

    private static double xAt(Element e, double t) {
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, t, s);
        return s.x;
    }

    @Test
    public void keyAtTimeZeroOnStaticPropertyOnlyChangesBase() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 0, 300, Easing.LINEAR, 0.01);
        assertEquals(300, e.x, 0);
        assertTrue(e.animations.isEmpty());
    }

    @Test
    public void firstLaterKeyAnimatesFromBase() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 2, 500, Easing.LINEAR, 0.01);
        assertEquals(1, e.animations.size());
        assertEquals(100, xAt(e, 0), 1e-9);
        assertEquals(300, xAt(e, 1), 1e-9);
        assertEquals(500, xAt(e, 2), 1e-9);
        assertEquals(500, xAt(e, 9), 1e-9);
    }

    @Test
    public void insertingBetweenKeysSplitsTheChain() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 2, 500, Easing.LINEAR, 0.01);
        Keyframes.setNumberKey(e, AnimatableProperty.X, 1, 0, Easing.LINEAR, 0.01);
        assertEquals(2, e.animations.size());
        assertEquals(0, xAt(e, 1), 1e-9);
        assertEquals(250, xAt(e, 1.5), 1e-9);
        List<Keyframes.Key> keys = Keyframes.keysOf(e, AnimatableProperty.X);
        assertEquals(3, keys.size());
        assertEquals(0, keys.get(0).time, 0);
        assertEquals(1, keys.get(1).time, 0);
        assertEquals(2, keys.get(2).time, 0);
    }

    @Test
    public void replacingAKeyKeepsCount() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 2, 500, Easing.LINEAR, 0.01);
        Keyframes.setNumberKey(e, AnimatableProperty.X, 2.005, 700, Easing.LINEAR, 0.01);
        assertEquals(2, Keyframes.keysOf(e, AnimatableProperty.X).size());
        assertEquals(700, xAt(e, 2.005), 1e-9);
    }

    @Test
    public void removingKeysLeavesStaticValue() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 2, 500, Easing.LINEAR, 0.01);
        assertTrue(Keyframes.removeKeyAt(e, AnimatableProperty.X, 2, 0.01));
        // One key (time 0, value 100) remains, so the property is static again.
        assertTrue(e.animations.isEmpty());
        assertEquals(100, e.x, 0);
        assertFalse(Keyframes.removeKeyAt(e, AnimatableProperty.X, 2, 0.01));
    }

    @Test
    public void tweensRoundTripThroughKeys() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 1, 200, Easing.EASE_OUT, 0.01);
        Keyframes.setNumberKey(e, AnimatableProperty.X, 3, 50, Easing.EASE_IN, 0.01);
        double a = xAt(e, 0.5);
        double b = xAt(e, 2);
        double c = xAt(e, 2.7);
        // Rebuilding from the keys must not change the animation.
        Keyframes.rebuild(e, AnimatableProperty.X, Keyframes.keysOf(e, AnimatableProperty.X));
        assertEquals(a, xAt(e, 0.5), 1e-9);
        assertEquals(b, xAt(e, 2), 1e-9);
        assertEquals(c, xAt(e, 2.7), 1e-9);
    }

    @Test
    public void colorKeys() {
        Element e = circle();
        e.fill = 0xFF000000;
        Keyframes.setColorKey(e, AnimatableProperty.FILL, 2, 0xFFFFFFFF, Easing.LINEAR, 0.01);
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 1, s);
        assertEquals(0xFF808080, s.fill);
    }

    @Test
    public void allKeyTimesMergesProperties() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 2, 500, Easing.LINEAR, 0.01);
        Keyframes.setNumberKey(e, AnimatableProperty.OPACITY, 2, 0, Easing.LINEAR, 0.01);
        Keyframes.setNumberKey(e, AnimatableProperty.OPACITY, 1, 1, Easing.LINEAR, 0.01);
        List<Double> times = Keyframes.allKeyTimes(e);
        assertEquals(3, times.size());
        assertEquals(0, times.get(0), 0);
        assertEquals(1, times.get(1), 0);
        assertEquals(2, times.get(2), 0);
    }

    @Test
    public void hasKeyAtUsesTolerance() {
        Element e = circle();
        Keyframes.setNumberKey(e, AnimatableProperty.X, 2, 500, Easing.LINEAR, 0.01);
        assertTrue(Keyframes.hasKeyAt(e, AnimatableProperty.X, 2.004, 0.01));
        assertFalse(Keyframes.hasKeyAt(e, AnimatableProperty.X, 2.5, 0.01));
    }
}
