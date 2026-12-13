package com.angrydino.motiongraphics.editor;

import com.angrydino.motiongraphics.engine.ElementState;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;

/**
 * Geometry of an element on the canvas: oriented box, hit testing, resize and rotate math.
 * All coordinates are project pixels. Hit testing uses the oriented bounding box, so a circle is
 * selectable at the corners of its box; this keeps small shapes easy to grab on a phone.
 */
public final class ElementGeometry {

    public enum Handle { NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_RIGHT, BOTTOM_LEFT, ROTATE }

    /** Smallest half size an element can be resized to. */
    public static final double MIN_HALF = 2;
    /** Hit thickness used for lines so they can be tapped. */
    public static final double MIN_HIT_HALF = 14;

    /** Oriented box: center, half sizes (already multiplied by scale) and rotation in degrees. */
    public static final class Box {
        public double cx;
        public double cy;
        public double hw;
        public double hh;
        public double rotation;
    }

    private ElementGeometry() {
    }

    public static Box boxOf(Element e, ElementState s) {
        Box b = new Box();
        b.cx = s.x;
        b.cy = s.y;
        b.rotation = s.rotation;
        double scale = s.scale;
        switch (e.type) {
            case CIRCLE:
                b.hw = s.radius * scale;
                b.hh = s.radius * scale;
                break;
            case LINE:
                b.hw = s.width / 2 * scale;
                b.hh = Math.max(s.strokeWidth, MIN_HIT_HALF * 2) / 2 * scale;
                break;
            case TEXT:
                b.hw = s.width / 2 * scale;
                b.hh = e.textHeight() / 2 * scale;
                break;
            default:
                b.hw = s.width / 2 * scale;
                b.hh = s.height / 2 * scale;
                break;
        }
        return b;
    }

    /** Corners clockwise from top-left: x0,y0,x1,y1,x2,y2,x3,y3. */
    public static double[] corners(Box b) {
        double[] out = new double[8];
        double[][] local = {{-b.hw, -b.hh}, {b.hw, -b.hh}, {b.hw, b.hh}, {-b.hw, b.hh}};
        for (int i = 0; i < 4; i++) {
            double[] p = toWorld(b, local[i][0], local[i][1]);
            out[i * 2] = p[0];
            out[i * 2 + 1] = p[1];
        }
        return out;
    }

    /** Axis-aligned bounds minX, minY, maxX, maxY of the rotated box. */
    public static double[] aabb(Box b) {
        double[] c = corners(b);
        double minX = c[0];
        double maxX = c[0];
        double minY = c[1];
        double maxY = c[1];
        for (int i = 2; i < 8; i += 2) {
            minX = Math.min(minX, c[i]);
            maxX = Math.max(maxX, c[i]);
            minY = Math.min(minY, c[i + 1]);
            maxY = Math.max(maxY, c[i + 1]);
        }
        return new double[]{minX, minY, maxX, maxY};
    }

    public static double[] toWorld(Box b, double lx, double ly) {
        double r = Math.toRadians(b.rotation);
        double cos = Math.cos(r);
        double sin = Math.sin(r);
        return new double[]{b.cx + lx * cos - ly * sin, b.cy + lx * sin + ly * cos};
    }

    public static double[] toLocal(Box b, double px, double py) {
        double r = Math.toRadians(b.rotation);
        double cos = Math.cos(r);
        double sin = Math.sin(r);
        double dx = px - b.cx;
        double dy = py - b.cy;
        return new double[]{dx * cos + dy * sin, -dx * sin + dy * cos};
    }

    /** True if the point is inside the box grown by {@code pad} on every side. */
    public static boolean contains(Box b, double px, double py, double pad) {
        double[] l = toLocal(b, px, py);
        double hw = Math.max(b.hw, MIN_HALF);
        double hh = Math.max(b.hh, MIN_HALF);
        return Math.abs(l[0]) <= hw + pad && Math.abs(l[1]) <= hh + pad;
    }

    /**
     * Which handle of the box is under the point. Handles are circles of radius
     * {@code handleRadius} on the corners; the rotate handle sits {@code rotateOffset} above the
     * top edge. Both are in project pixels, so callers divide screen sizes by the zoom.
     */
    public static Handle hitHandle(Box b, double px, double py, double handleRadius, double rotateOffset) {
        double[] l = toLocal(b, px, py);
        if (dist(l[0], l[1], 0, -b.hh - rotateOffset) <= handleRadius) {
            return Handle.ROTATE;
        }
        if (dist(l[0], l[1], -b.hw, -b.hh) <= handleRadius) {
            return Handle.TOP_LEFT;
        }
        if (dist(l[0], l[1], b.hw, -b.hh) <= handleRadius) {
            return Handle.TOP_RIGHT;
        }
        if (dist(l[0], l[1], b.hw, b.hh) <= handleRadius) {
            return Handle.BOTTOM_RIGHT;
        }
        if (dist(l[0], l[1], -b.hw, b.hh) <= handleRadius) {
            return Handle.BOTTOM_LEFT;
        }
        return Handle.NONE;
    }

    /**
     * New unscaled half sizes {hw, hh} when a corner is dragged to (px, py). The center stays
     * fixed. With {@code keepAspect} both halves grow by the same factor.
     */
    public static double[] resizedHalves(Box b, double scale, double px, double py, boolean keepAspect) {
        double s = scale <= 0 ? 1 : scale;
        double[] l = toLocal(b, px, py);
        double hw = Math.max(MIN_HALF, Math.abs(l[0]) / s);
        double hh = Math.max(MIN_HALF, Math.abs(l[1]) / s);
        if (keepAspect) {
            double baseW = Math.max(MIN_HALF, b.hw / s);
            double baseH = Math.max(MIN_HALF, b.hh / s);
            double f = Math.max(hw / baseW, hh / baseH);
            hw = Math.max(MIN_HALF, baseW * f);
            hh = Math.max(MIN_HALF, baseH * f);
        }
        return new double[]{hw, hh};
    }

    /** Rotation in degrees (-180..180] for a pointer at (px, py); snaps to 15 degree steps when close. */
    public static double rotationFor(Box b, double px, double py, boolean snap) {
        double deg = Math.toDegrees(Math.atan2(py - b.cy, px - b.cx)) + 90;
        while (deg > 180) {
            deg -= 360;
        }
        while (deg <= -180) {
            deg += 360;
        }
        if (snap) {
            double nearest = Math.round(deg / 15.0) * 15.0;
            if (Math.abs(deg - nearest) <= 3.5) {
                deg = nearest;
                if (deg <= -180) {
                    deg += 360;
                }
            }
        }
        return deg;
    }

    /** Whether corner resizing should keep the element's proportions. */
    public static boolean keepsAspect(ElementType type) {
        return type == ElementType.CIRCLE || type == ElementType.SQUARE || type == ElementType.TEXT
                || type == ElementType.PATH;
    }

    private static double dist(double x1, double y1, double x2, double y2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        return Math.sqrt(dx * dx + dy * dy);
    }
}
