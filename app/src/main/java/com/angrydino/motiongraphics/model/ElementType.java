package com.angrydino.motiongraphics.model;

/** Every element type the engine can draw. The JSON name is the schema value. */
public enum ElementType {
    CIRCLE("circle"),
    RECTANGLE("rectangle"),
    ROUNDED_RECTANGLE("rounded_rectangle"),
    SQUARE("square"),
    ELLIPSE("ellipse"),
    LINE("line"),
    POLYGON("polygon"),
    STAR("star"),
    ARROW("arrow"),
    PATH("path"),
    TEXT("text");

    private final String jsonName;

    ElementType(String jsonName) {
        this.jsonName = jsonName;
    }

    public String jsonName() {
        return jsonName;
    }

    /** Returns the type for a schema name, accepting "rect" as an alias, or null if unknown. */
    public static ElementType fromJson(String name) {
        if (name == null) {
            return null;
        }
        String n = name.trim().toLowerCase(java.util.Locale.US);
        if ("rect".equals(n)) {
            return RECTANGLE;
        }
        if ("rounded_rect".equals(n)) {
            return ROUNDED_RECTANGLE;
        }
        for (ElementType t : values()) {
            if (t.jsonName.equals(n)) {
                return t;
            }
        }
        return null;
    }

    /** True if the element's size is described by width/height rather than radius. */
    public boolean usesBox() {
        return this != CIRCLE;
    }
}
