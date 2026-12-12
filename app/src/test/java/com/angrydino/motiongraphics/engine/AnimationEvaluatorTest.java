package com.angrydino.motiongraphics.engine;

import static org.junit.Assert.assertEquals;

import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Easing;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.PropertyAnimation;
import com.angrydino.motiongraphics.model.Scene;

import org.junit.Test;

public class AnimationEvaluatorTest {

    private static PropertyAnimation anim(String prop, double from, double to, double start, double dur, Easing e) {
        PropertyAnimation a = new PropertyAnimation();
        a.property = prop;
        a.from = from;
        a.to = to;
        a.start = start;
        a.duration = dur;
        a.easing = e;
        return a;
    }

    private static Element circle() {
        Element e = new Element();
        e.type = ElementType.CIRCLE;
        e.x = 10;
        e.opacity = 1;
        return e;
    }

    @Test
    public void linearInterpolation() {
        Element e = circle();
        e.animations.add(anim(AnimatableProperty.X, 0, 100, 1, 2, Easing.LINEAR));
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 2, s);
        assertEquals(50, s.x, 1e-9);
    }

    @Test
    public void holdsFromBeforeStartAndToAfterEnd() {
        Element e = circle();
        e.animations.add(anim(AnimatableProperty.X, 20, 80, 1, 1, Easing.LINEAR));
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 0, s);
        assertEquals(20, s.x, 0);
        AnimationEvaluator.evaluate(e, 5, s);
        assertEquals(80, s.x, 0);
    }

    @Test
    public void unanimatedPropertyKeepsBase() {
        Element e = circle();
        e.animations.add(anim(AnimatableProperty.Y, 0, 1, 0, 1, Easing.LINEAR));
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 0.5, s);
        assertEquals(10, s.x, 0);
    }

    @Test
    public void sequentialAnimationsChain() {
        Element e = circle();
        e.animations.add(anim(AnimatableProperty.X, 0, 100, 0, 1, Easing.LINEAR));
        e.animations.add(anim(AnimatableProperty.X, 100, 0, 2, 1, Easing.LINEAR));
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 1.5, s);
        assertEquals(100, s.x, 0);
        AnimationEvaluator.evaluate(e, 2.5, s);
        assertEquals(50, s.x, 1e-9);
    }

    @Test
    public void easingEndpointsAndMidpoint() {
        for (Easing e : Easing.values()) {
            assertEquals(0, e.apply(0), 0);
            assertEquals(1, e.apply(1), 0);
        }
        assertEquals(0.5, Easing.LINEAR.apply(0.5), 0);
        assertEquals(0.5, Easing.EASE_IN_OUT.apply(0.5), 1e-9);
        // ease_in is slow at first, ease_out is fast at first
        assertEquals(true, Easing.EASE_IN.apply(0.25) < 0.25);
        assertEquals(true, Easing.EASE_OUT.apply(0.25) > 0.25);
    }

    @Test
    public void colorTransition() {
        Element e = circle();
        PropertyAnimation a = new PropertyAnimation();
        a.property = AnimatableProperty.FILL;
        a.fromColor = 0xFF000000;
        a.toColor = 0xFFFFFFFF;
        a.start = 0;
        a.duration = 2;
        e.animations.add(a);
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 1, s);
        assertEquals(0xFF808080, s.fill);
    }

    @Test
    public void opacityIsClamped() {
        Element e = circle();
        e.animations.add(anim(AnimatableProperty.OPACITY, 0, 1, 0, 1, Easing.LINEAR));
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 10, s);
        assertEquals(1, s.opacity, 0);
    }

    @Test
    public void timelineLocatesScenes() {
        Project p = new Project();
        for (int i = 0; i < 3; i++) {
            Scene sc = new Scene();
            sc.duration = 2;
            p.scenes.add(sc);
        }
        Timeline.Position pos = new Timeline.Position();
        Timeline.locate(p, 3, pos);
        assertEquals(1, pos.sceneIndex);
        assertEquals(1, pos.localTime, 1e-9);
        Timeline.locate(p, 99, pos);
        assertEquals(2, pos.sceneIndex);
        assertEquals(2, pos.localTime, 1e-9);
        Timeline.locate(p, -5, pos);
        assertEquals(0, pos.sceneIndex);
        assertEquals(4, Timeline.sceneStart(p, 2), 0);
        assertEquals("1:05.5", Timeline.formatTime(65.5));
        assertEquals("1m 20s", Timeline.formatDuration(80));
    }
}
