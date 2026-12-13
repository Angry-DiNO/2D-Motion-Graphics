package com.angrydino.motiongraphics.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.angrydino.motiongraphics.engine.AnimationEvaluator;
import com.angrydino.motiongraphics.engine.ElementState;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class GeometryTest {

    private static ElementGeometry.Box box(double cx, double cy, double hw, double hh, double rot) {
        ElementGeometry.Box b = new ElementGeometry.Box();
        b.cx = cx;
        b.cy = cy;
        b.hw = hw;
        b.hh = hh;
        b.rotation = rot;
        return b;
    }

    @Test
    public void cornersOfUnrotatedBox() {
        double[] c = ElementGeometry.corners(box(100, 100, 50, 20, 0));
        assertEquals(50, c[0], 1e-9);
        assertEquals(80, c[1], 1e-9);
        assertEquals(150, c[4], 1e-9);
        assertEquals(120, c[5], 1e-9);
    }

    @Test
    public void rotatedBoxCornersAndBounds() {
        ElementGeometry.Box b = box(0, 0, 10, 10, 45);
        double[] bounds = ElementGeometry.aabb(b);
        double diag = 10 * Math.sqrt(2);
        assertEquals(-diag, bounds[0], 1e-9);
        assertEquals(diag, bounds[2], 1e-9);
    }

    @Test
    public void hitTestRespectsRotation() {
        ElementGeometry.Box b = box(100, 100, 100, 10, 90);
        // A 200x20 box rotated 90 degrees is tall and narrow.
        assertTrue(ElementGeometry.contains(b, 100, 190, 0));
        assertFalse(ElementGeometry.contains(b, 190, 100, 0));
        assertTrue(ElementGeometry.contains(b, 120, 100, 12));
    }

    @Test
    public void localWorldRoundTrip() {
        ElementGeometry.Box b = box(30, 40, 10, 10, 33);
        double[] w = ElementGeometry.toWorld(b, 7, -4);
        double[] l = ElementGeometry.toLocal(b, w[0], w[1]);
        assertEquals(7, l[0], 1e-9);
        assertEquals(-4, l[1], 1e-9);
    }

    @Test
    public void handleHitTesting() {
        ElementGeometry.Box b = box(100, 100, 50, 30, 0);
        assertEquals(ElementGeometry.Handle.TOP_LEFT, ElementGeometry.hitHandle(b, 52, 72, 10, 40));
        assertEquals(ElementGeometry.Handle.BOTTOM_RIGHT, ElementGeometry.hitHandle(b, 148, 128, 10, 40));
        assertEquals(ElementGeometry.Handle.ROTATE, ElementGeometry.hitHandle(b, 100, 30, 10, 40));
        assertEquals(ElementGeometry.Handle.NONE, ElementGeometry.hitHandle(b, 100, 100, 10, 40));
    }

    @Test
    public void rotatedRotateHandleIsHit() {
        ElementGeometry.Box b = box(100, 100, 50, 30, 90);
        // Rotated 90 degrees clockwise, "above" the box is to the right of it.
        double[] w = ElementGeometry.toWorld(b, 0, -30 - 40);
        assertEquals(ElementGeometry.Handle.ROTATE, ElementGeometry.hitHandle(b, w[0], w[1], 10, 40));
    }

    @Test
    public void resizeKeepsCenterAndAccountsForScale() {
        ElementGeometry.Box b = box(100, 100, 100, 50, 0); // already includes scale 2
        double[] h = ElementGeometry.resizedHalves(b, 2, 300, 200, false);
        assertEquals(100, h[0], 1e-9);
        assertEquals(50, h[1], 1e-9);
    }

    @Test
    public void resizeKeepAspectUsesLargestFactor() {
        ElementGeometry.Box b = box(0, 0, 50, 25, 0);
        double[] h = ElementGeometry.resizedHalves(b, 1, 100, 25, true);
        assertEquals(100, h[0], 1e-9);
        assertEquals(50, h[1], 1e-9);
    }

    @Test
    public void resizeNeverCollapses() {
        ElementGeometry.Box b = box(0, 0, 50, 25, 0);
        double[] h = ElementGeometry.resizedHalves(b, 1, 0, 0, false);
        assertEquals(ElementGeometry.MIN_HALF, h[0], 0);
        assertEquals(ElementGeometry.MIN_HALF, h[1], 0);
    }

    @Test
    public void rotationFromPointerAndSnap() {
        ElementGeometry.Box b = box(0, 0, 10, 10, 0);
        assertEquals(0, ElementGeometry.rotationFor(b, 0, -100, false), 1e-9);
        assertEquals(90, ElementGeometry.rotationFor(b, 100, 0, false), 1e-9);
        assertEquals(180, ElementGeometry.rotationFor(b, 0, 100, false), 1e-9);
        assertEquals(-90, ElementGeometry.rotationFor(b, -100, 0, false), 1e-9);
        // 2 degrees off 90 snaps; 7 degrees off does not.
        double near = ElementGeometry.rotationFor(b, 100, 3.5, true);
        assertEquals(90, near, 1e-9);
        double far = ElementGeometry.rotationFor(b, 100, 12.3, true);
        assertTrue(Math.abs(far - 90) > 1);
    }

    @Test
    public void boxOfUsesAnimatedStateAndScale() {
        Element e = new Element();
        e.type = ElementType.CIRCLE;
        e.radius = 50;
        e.scale = 2;
        e.x = 10;
        e.y = 20;
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, 0, s);
        ElementGeometry.Box b = ElementGeometry.boxOf(e, s);
        assertEquals(100, b.hw, 0);
        assertEquals(100, b.hh, 0);
        assertEquals(10, b.cx, 0);
    }

    @Test
    public void lineAndTextBoxes() {
        Element line = new Element();
        line.type = ElementType.LINE;
        line.width = 300;
        line.strokeWidth = 4;
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(line, 0, s);
        ElementGeometry.Box lb = ElementGeometry.boxOf(line, s);
        assertEquals(150, lb.hw, 0);
        assertEquals(ElementGeometry.MIN_HIT_HALF, lb.hh, 0);

        Element text = new Element();
        text.type = ElementType.TEXT;
        text.width = 400;
        text.fontSize = 50;
        text.text = "a\nb";
        AnimationEvaluator.evaluate(text, 0, s);
        ElementGeometry.Box tb = ElementGeometry.boxOf(text, s);
        assertEquals(200, tb.hw, 0);
        assertEquals(50 * 1.2 * 2 / 2, tb.hh, 1e-9);
    }

    @Test
    public void snapToCanvasCenterAndEdges() {
        double[] box = {440, 190, 540, 290}; // center 490,240 in a 1000x500 canvas
        SnapEngine.Result r = SnapEngine.snap(box, 1000, 500, new ArrayList<double[]>(), 12);
        assertEquals(10, r.dx, 1e-9);
        assertEquals(10, r.dy, 1e-9);
        assertEquals(2, r.guides.size());
    }

    @Test
    public void snapIgnoresFarTargets() {
        double[] box = {300, 100, 400, 200};
        SnapEngine.Result r = SnapEngine.snap(box, 1000, 500, new ArrayList<double[]>(), 8);
        assertEquals(0, r.dx, 0);
        assertEquals(0, r.dy, 0);
        assertTrue(r.guides.isEmpty());
    }

    @Test
    public void snapToOtherElements() {
        List<double[]> others = new ArrayList<double[]>();
        others.add(new double[]{600, 50, 700, 150});
        double[] box = {303, 400, 403, 450};
        // Right edge 403 is far; center x 353 is far; no match on x. y: 400..450 vs 50..150 none.
        assertEquals(0, SnapEngine.snap(box, 1000, 500, others, 5).dx, 0);
        double[] box2 = {596, 300, 696, 360};
        SnapEngine.Result r = SnapEngine.snap(box2, 1000, 500, others, 6);
        assertEquals(4, r.dx, 1e-9);
    }
}
