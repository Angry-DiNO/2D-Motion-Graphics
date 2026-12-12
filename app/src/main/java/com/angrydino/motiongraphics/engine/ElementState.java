package com.angrydino.motiongraphics.engine;

/** Reusable holder for an element's resolved values at one instant (avoids per-frame allocation). */
public final class ElementState {
    public double x;
    public double y;
    public double scale;
    public double rotation;
    public double opacity;
    public double width;
    public double height;
    public double radius;
    public double strokeWidth;
    public int fill;
    public int stroke;
}
