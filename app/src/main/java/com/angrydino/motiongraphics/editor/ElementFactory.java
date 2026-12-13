package com.angrydino.motiongraphics.editor;

import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.ProjectSettings;

/** Creates new elements with sensible sizes for the project's resolution. */
public final class ElementFactory {

    public static final String SAMPLE_PATH = "M50,92 L12,52 A20,20 0 0,1 50,26 A20,20 0 0,1 88,52 Z";

    private ElementFactory() {
    }

    /** @param fill the new element's fill color (callers take it from the swatch palette) */
    public static Element create(ElementType type, double x, double y, ProjectSettings s, int fill) {
        double m = Math.min(s.width, s.height);
        Element e = new Element();
        e.type = type;
        e.x = x;
        e.y = y;
        e.fill = fill;
        e.hasFill = true;
        switch (type) {
            case CIRCLE:
                e.radius = m * 0.12;
                e.width = e.radius * 2;
                e.height = e.radius * 2;
                break;
            case RECTANGLE:
                e.width = m * 0.32;
                e.height = m * 0.2;
                break;
            case ROUNDED_RECTANGLE:
                e.width = m * 0.32;
                e.height = m * 0.2;
                e.cornerRadius = m * 0.035;
                break;
            case SQUARE:
                e.width = m * 0.22;
                e.height = e.width;
                break;
            case ELLIPSE:
                e.width = m * 0.32;
                e.height = m * 0.2;
                break;
            case LINE:
                e.width = m * 0.35;
                e.height = 0;
                e.hasFill = false;
                e.hasStroke = true;
                e.stroke = fill;
                e.strokeWidth = Math.max(4, m * 0.008);
                break;
            case POLYGON:
                e.width = m * 0.24;
                e.height = m * 0.24;
                e.sides = 6;
                break;
            case STAR:
                e.width = m * 0.26;
                e.height = m * 0.26;
                e.sides = 5;
                e.innerRatio = 0.45;
                break;
            case ARROW:
                e.width = m * 0.32;
                e.height = m * 0.16;
                break;
            case PATH:
                e.width = m * 0.22;
                e.height = m * 0.22;
                e.pathData = SAMPLE_PATH;
                break;
            case TEXT:
                e.text = "Your text";
                e.fontSize = Math.max(16, m * 0.07);
                e.width = m * 0.7;
                e.height = 0;
                break;
            default:
                break;
        }
        return e;
    }
}
