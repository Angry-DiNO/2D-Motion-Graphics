package com.angrydino.motiongraphics.model;

import java.util.ArrayList;
import java.util.List;

/**
 * One drawable layer in a scene. Positions are the element's center in project pixels.
 * Fields are public for a compact, allocation-free render loop; mutate through editors only.
 */
public final class Element {

    public String id;
    public ElementType type;
    public String name;

    public double x;
    public double y;
    public double width = 200;
    public double height = 200;
    /** Circle radius. */
    public double radius = 100;
    public double rotation;
    public double scale = 1;
    public double opacity = 1;

    public boolean hasFill = true;
    public int fill = 0xFFFFFFFF;
    public boolean hasStroke;
    public int stroke = 0xFF000000;
    public double strokeWidth;
    /** Corner radius for rounded rectangles. */
    public double cornerRadius = 24;

    /** Polygon side count or star point count. */
    public int sides = 5;
    /** Star inner radius as a fraction of the outer radius. */
    public double innerRatio = 0.5;
    /** SVG path data, drawn inside the element's width x height box. */
    public String pathData;

    public String text;
    public double fontSize = 64;
    public boolean bold;
    /** left, center or right. */
    public String align = "center";

    public boolean visible = true;
    public boolean locked;

    public final List<PropertyAnimation> animations = new ArrayList<PropertyAnimation>();

    public Element copy() {
        Element e = new Element();
        e.id = id;
        e.type = type;
        e.name = name;
        e.x = x;
        e.y = y;
        e.width = width;
        e.height = height;
        e.radius = radius;
        e.rotation = rotation;
        e.scale = scale;
        e.opacity = opacity;
        e.hasFill = hasFill;
        e.fill = fill;
        e.hasStroke = hasStroke;
        e.stroke = stroke;
        e.strokeWidth = strokeWidth;
        e.cornerRadius = cornerRadius;
        e.sides = sides;
        e.innerRatio = innerRatio;
        e.pathData = pathData;
        e.text = text;
        e.fontSize = fontSize;
        e.bold = bold;
        e.align = align;
        e.visible = visible;
        e.locked = locked;
        for (PropertyAnimation a : animations) {
            e.animations.add(a.copy());
        }
        return e;
    }
}
