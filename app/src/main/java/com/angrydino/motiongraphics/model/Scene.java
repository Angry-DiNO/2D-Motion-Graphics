package com.angrydino.motiongraphics.model;

import java.util.ArrayList;
import java.util.List;

/** A timed section of the video. Elements are drawn in list order (first = bottom). */
public final class Scene {

    public String id;
    public String name;
    /** Seconds. */
    public double duration = 5;
    public int background = 0xFF101820;
    public final List<Element> elements = new ArrayList<Element>();

    public Scene copy() {
        Scene s = new Scene();
        s.id = id;
        s.name = name;
        s.duration = duration;
        s.background = background;
        for (Element e : elements) {
            s.elements.add(e.copy());
        }
        return s;
    }
}
