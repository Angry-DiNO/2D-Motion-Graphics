package com.angrydino.motiongraphics.schema;

import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Colors;
import com.angrydino.motiongraphics.model.Easing;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.FontFamilies;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.ProjectSettings;
import com.angrydino.motiongraphics.model.PropertyAnimation;
import com.angrydino.motiongraphics.model.Scene;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses, validates and serializes the versioned project document (the "code" in code-to-video).
 *
 * <p>The parser never executes anything: it only maps known keys onto the model and reports
 * every problem with its JSON path, so AI output and imported files can be checked safely.
 */
public final class ProjectJson {

    public static final int MAX_SCENES = 200;
    public static final int MAX_ELEMENTS_PER_SCENE = 500;
    public static final int MAX_ANIMATIONS_PER_ELEMENT = 100;
    public static final double MAX_SCENE_SECONDS = 600;
    public static final int MAX_TEXT_LENGTH = 2000;
    public static final int MAX_PATH_LENGTH = 20000;
    public static final int MAX_NAME_LENGTH = 120;

    private static final double EPSILON = 1e-6;

    private static final Set<String> ROOT_KEYS = setOf("version", "meta", "settings", "scenes");
    private static final Set<String> SETTINGS_KEYS = setOf("width", "height", "fps", "duration");
    private static final Set<String> SCENE_KEYS = setOf("id", "name", "duration", "background", "elements");
    private static final Set<String> ELEMENT_KEYS = setOf("id", "type", "name", "x", "y", "width",
            "height", "size", "radius", "rotation", "scale", "opacity", "fill", "stroke", "strokeWidth",
            "cornerRadius", "sides", "points", "innerRatio", "path", "text", "fontSize", "fontWeight",
            "align", "visible", "locked", "animations", "start", "duration", "fontFamily", "fontStyle",
            "letterSpacing", "lineHeight", "textBackground");
    private static final Set<String> ANIMATION_KEYS = setOf("property", "from", "to", "start",
            "duration", "easing");
    private static final List<String> ALIGNMENTS = Arrays.asList("left", "center", "right");

    private ProjectJson() {
    }

    // ------------------------------------------------------------------ parsing

    public static ParseResult parse(String json) {
        Context c = new Context();
        if (json == null || json.trim().length() == 0) {
            c.error("", "The document is empty");
            return c.result(null);
        }
        Object root;
        try {
            root = new JSONTokener(json).nextValue();
        } catch (JSONException e) {
            c.error("", "Invalid JSON: " + e.getMessage());
            return c.result(null);
        }
        if (!(root instanceof JSONObject)) {
            c.error("", "The document must be a JSON object");
            return c.result(null);
        }
        Project p = parseRoot((JSONObject) root, c);
        return c.result(c.hasErrors() ? null : p);
    }

    private static Project parseRoot(JSONObject o, Context c) {
        warnUnknown(o, ROOT_KEYS, "", c);
        Project p = new Project();

        if (!o.has("version")) {
            c.error("version", "Required (current version is " + Project.SCHEMA_VERSION + ")");
        } else {
            Object v = o.opt("version");
            if (!(v instanceof Number) || ((Number) v).doubleValue() != Math.floor(((Number) v).doubleValue())) {
                c.error("version", "Must be a whole number");
            } else {
                int version = ((Number) v).intValue();
                if (version < 1) {
                    c.error("version", "Must be 1 or higher");
                } else if (version > Project.SCHEMA_VERSION) {
                    c.error("version", "Version " + version + " is newer than this app supports ("
                            + Project.SCHEMA_VERSION + "). Update the app to open it.");
                }
            }
        }

        JSONObject meta = o.optJSONObject("meta");
        if (o.has("meta") && meta == null) {
            c.error("meta", "Must be an object");
        }
        if (meta != null) {
            p.id = optString(meta, "id", null, "meta.id", c);
            p.name = optString(meta, "name", null, "meta.name", c);
            p.createdAt = (long) optNumber(meta, "created", 0, "meta.created", c);
            p.modifiedAt = (long) optNumber(meta, "modified", 0, "meta.modified", c);
            if (p.name != null && p.name.length() > MAX_NAME_LENGTH) {
                p.name = p.name.substring(0, MAX_NAME_LENGTH);
                c.warn("meta.name", "Name was longer than " + MAX_NAME_LENGTH + " characters and was shortened");
            }
        }

        JSONObject settings = o.optJSONObject("settings");
        if (settings == null) {
            c.error("settings", o.has("settings") ? "Must be an object" : "Required");
        } else {
            parseSettings(settings, p.settings, c);
        }

        JSONArray scenes = o.optJSONArray("scenes");
        if (scenes == null) {
            c.error("scenes", o.has("scenes") ? "Must be an array" : "Required");
        } else if (scenes.length() == 0) {
            c.error("scenes", "At least one scene is required");
        } else if (scenes.length() > MAX_SCENES) {
            c.error("scenes", "At most " + MAX_SCENES + " scenes are supported");
        } else {
            for (int i = 0; i < scenes.length(); i++) {
                String path = "scenes[" + i + "]";
                JSONObject so = scenes.optJSONObject(i);
                if (so == null) {
                    c.error(path, "Must be an object");
                    continue;
                }
                p.scenes.add(parseScene(so, path, i, p.settings, c));
            }
        }

        if (settings != null && settings.has("duration") && !c.hasErrors()) {
            double declared = settings.optDouble("duration", 0);
            double actual = p.durationSeconds();
            if (Math.abs(declared - actual) > 0.01) {
                c.warn("settings.duration", "Declared " + fmt(declared) + "s but scenes add up to "
                        + fmt(actual) + "s; the scene total is used");
            }
        }
        return p;
    }

    private static void parseSettings(JSONObject o, ProjectSettings s, Context c) {
        warnUnknown(o, SETTINGS_KEYS, "settings", c);
        s.width = requiredInt(o, "width", "settings.width", c, 1920);
        s.height = requiredInt(o, "height", "settings.height", c, 1080);
        checkRange(s.width, ProjectSettings.MIN_SIZE, ProjectSettings.MAX_SIZE, "settings.width", c);
        checkRange(s.height, ProjectSettings.MIN_SIZE, ProjectSettings.MAX_SIZE, "settings.height", c);
        s.fps = (int) optNumber(o, "fps", 30, "settings.fps", c);
        if (!ProjectSettings.isSupportedFps(s.fps)) {
            c.error("settings.fps", "Must be 24, 30 or 60 (got " + s.fps + ")");
        }
        if (o.has("duration")) {
            double d = optNumber(o, "duration", 0, "settings.duration", c);
            if (d <= 0) {
                c.error("settings.duration", "Must be greater than 0");
            }
        }
    }

    private static Scene parseScene(JSONObject o, String path, int index, ProjectSettings settings, Context c) {
        warnUnknown(o, SCENE_KEYS, path, c);
        Scene s = new Scene();
        s.id = optString(o, "id", null, path + ".id", c);
        if (s.id == null || s.id.trim().length() == 0) {
            s.id = "scene_" + (index + 1);
            c.warn(path + ".id", "Missing; assigned \"" + s.id + "\"");
        }
        if (!c.sceneIds.add(s.id)) {
            c.error(path + ".id", "Duplicate scene id \"" + s.id + "\"");
        }
        s.name = optString(o, "name", null, path + ".name", c);
        if (!o.has("duration")) {
            c.error(path + ".duration", "Required (seconds)");
        } else {
            s.duration = optNumber(o, "duration", 5, path + ".duration", c);
            if (s.duration <= 0) {
                c.error(path + ".duration", "Must be greater than 0");
            } else if (s.duration > MAX_SCENE_SECONDS) {
                c.error(path + ".duration", "Must be at most " + fmt(MAX_SCENE_SECONDS) + " seconds");
            }
        }
        s.background = optColor(o, "background", 0xFF000000, path + ".background", c);

        if (o.has("elements")) {
            JSONArray els = o.optJSONArray("elements");
            if (els == null) {
                c.error(path + ".elements", "Must be an array");
            } else if (els.length() > MAX_ELEMENTS_PER_SCENE) {
                c.error(path + ".elements", "At most " + MAX_ELEMENTS_PER_SCENE + " elements per scene");
            } else {
                for (int i = 0; i < els.length(); i++) {
                    String ep = path + ".elements[" + i + "]";
                    JSONObject eo = els.optJSONObject(i);
                    if (eo == null) {
                        c.error(ep, "Must be an object");
                        continue;
                    }
                    Element e = parseElement(eo, ep, s, settings, c);
                    if (e != null) {
                        s.elements.add(e);
                    }
                }
            }
        }
        return s;
    }

    private static Element parseElement(JSONObject o, String path, Scene scene, ProjectSettings settings, Context c) {
        warnUnknown(o, ELEMENT_KEYS, path, c);
        String typeName = optString(o, "type", null, path + ".type", c);
        ElementType type = ElementType.fromJson(typeName);
        if (type == null) {
            c.error(path + ".type", typeName == null ? "Required" : "Unknown element type \"" + typeName
                    + "\". Supported: " + supportedTypes());
            return null;
        }
        Element e = new Element();
        e.type = type;
        e.id = optString(o, "id", null, path + ".id", c);
        if (e.id == null || e.id.trim().length() == 0) {
            e.id = type.jsonName() + "_" + (c.elementIds.size() + 1);
            c.warn(path + ".id", "Missing; assigned \"" + e.id + "\"");
        }
        if (!c.elementIds.add(e.id)) {
            c.error(path + ".id", "Duplicate element id \"" + e.id + "\"");
        }
        e.name = optString(o, "name", null, path + ".name", c);
        e.x = optNumber(o, "x", settings.width / 2.0, path + ".x", c);
        e.y = optNumber(o, "y", settings.height / 2.0, path + ".y", c);

        if (type == ElementType.SQUARE) {
            double size = optNumber(o, "size", optNumber(o, "width", 200, path + ".width", c), path + ".size", c);
            e.width = size;
            e.height = size;
            positive(size, path + ".size", c);
        } else if (type == ElementType.CIRCLE) {
            e.radius = optNumber(o, "radius", 100, path + ".radius", c);
            positive(e.radius, path + ".radius", c);
            e.width = e.radius * 2;
            e.height = e.radius * 2;
        } else if (type == ElementType.LINE) {
            e.width = optNumber(o, "width", 300, path + ".width", c);
            e.height = 0;
            positive(e.width, path + ".width", c);
        } else {
            e.width = optNumber(o, "width", 200, path + ".width", c);
            e.height = optNumber(o, "height", type == ElementType.TEXT ? 0 : 200, path + ".height", c);
            positive(e.width, path + ".width", c);
            if (type != ElementType.TEXT) {
                positive(e.height, path + ".height", c);
            }
        }

        e.rotation = optNumber(o, "rotation", 0, path + ".rotation", c);
        e.scale = optNumber(o, "scale", 1, path + ".scale", c);
        if (e.scale < 0) {
            c.error(path + ".scale", "Must not be negative");
        }
        e.opacity = optNumber(o, "opacity", 1, path + ".opacity", c);
        if (e.opacity < 0 || e.opacity > 1) {
            c.error(path + ".opacity", "Must be between 0 and 1");
        }

        boolean defaultFill = type != ElementType.LINE;
        if (o.has("fill") && "none".equals(o.opt("fill"))) {
            e.hasFill = false;
        } else if (o.has("fill")) {
            e.hasFill = true;
            e.fill = optColor(o, "fill", 0xFFFFFFFF, path + ".fill", c);
        } else {
            e.hasFill = defaultFill;
        }
        if (o.has("stroke") && !"none".equals(o.opt("stroke"))) {
            e.hasStroke = true;
            e.stroke = optColor(o, "stroke", 0xFF000000, path + ".stroke", c);
        }
        e.strokeWidth = optNumber(o, "strokeWidth", type == ElementType.LINE ? 8 : (e.hasStroke ? 4 : 0),
                path + ".strokeWidth", c);
        if (e.strokeWidth < 0) {
            c.error(path + ".strokeWidth", "Must not be negative");
        }
        if (type == ElementType.LINE) {
            // Lines are drawn with the stroke; let "fill" act as the line color for convenience.
            if (!e.hasStroke) {
                e.hasStroke = true;
                e.stroke = o.has("fill") && e.hasFill ? e.fill : 0xFFFFFFFF;
            }
            e.hasFill = false;
            positive(e.strokeWidth, path + ".strokeWidth", c);
        }
        e.cornerRadius = optNumber(o, "cornerRadius", type == ElementType.ROUNDED_RECTANGLE ? 24 : 0,
                path + ".cornerRadius", c);
        if (e.cornerRadius < 0) {
            c.error(path + ".cornerRadius", "Must not be negative");
        }

        if (type == ElementType.POLYGON || type == ElementType.STAR) {
            String key = type == ElementType.STAR && o.has("points") ? "points" : "sides";
            e.sides = (int) optNumber(o, key, type == ElementType.POLYGON ? 6 : 5, path + "." + key, c);
            checkRange(e.sides, 3, 64, path + "." + key, c);
        }
        if (type == ElementType.STAR) {
            e.innerRatio = optNumber(o, "innerRatio", 0.5, path + ".innerRatio", c);
            if (e.innerRatio < 0.05 || e.innerRatio > 0.95) {
                c.error(path + ".innerRatio", "Must be between 0.05 and 0.95");
            }
        }
        if (type == ElementType.PATH) {
            e.pathData = optString(o, "path", null, path + ".path", c);
            String problem = PathDataCheck.check(e.pathData, MAX_PATH_LENGTH);
            if (problem != null) {
                c.error(path + ".path", problem);
            }
        }
        if (type == ElementType.TEXT) {
            e.text = optString(o, "text", null, path + ".text", c);
            if (e.text == null || e.text.length() == 0) {
                c.error(path + ".text", "Required for text elements");
            } else if (e.text.length() > MAX_TEXT_LENGTH) {
                c.error(path + ".text", "At most " + MAX_TEXT_LENGTH + " characters");
            }
            e.fontSize = optNumber(o, "fontSize", 64, path + ".fontSize", c);
            if (e.fontSize <= 0 || e.fontSize > 1000) {
                c.error(path + ".fontSize", "Must be between 1 and 1000");
            }
            String weight = optString(o, "fontWeight", "normal", path + ".fontWeight", c);
            e.bold = "bold".equalsIgnoreCase(weight) || "700".equals(weight) || "800".equals(weight)
                    || "900".equals(weight);
            e.italic = "italic".equalsIgnoreCase(optString(o, "fontStyle", "normal", path + ".fontStyle", c));
            e.fontFamily = optString(o, "fontFamily", FontFamilies.DEFAULT, path + ".fontFamily", c);
            if (!FontFamilies.isSupported(e.fontFamily)) {
                c.warn(path + ".fontFamily", "Unsupported font \"" + e.fontFamily + "\"; using "
                        + FontFamilies.DEFAULT);
                e.fontFamily = FontFamilies.DEFAULT;
            }
            e.letterSpacing = optNumber(o, "letterSpacing", 0, path + ".letterSpacing", c);
            if (e.letterSpacing < -1 || e.letterSpacing > 5) {
                c.error(path + ".letterSpacing", "Must be between -1 and 5 (em)");
            }
            e.lineSpacing = optNumber(o, "lineHeight", 1, path + ".lineHeight", c);
            if (e.lineSpacing < 0.3 || e.lineSpacing > 5) {
                c.error(path + ".lineHeight", "Must be between 0.3 and 5");
                e.lineSpacing = 1;
            }
            if (o.has("textBackground") && !"none".equals(o.opt("textBackground"))) {
                e.hasBackground = true;
                e.background = optColor(o, "textBackground", 0xFF000000, path + ".textBackground", c);
            }
            e.align = optString(o, "align", "center", path + ".align", c);
            if (!ALIGNMENTS.contains(e.align)) {
                c.error(path + ".align", "Must be left, center or right");
                e.align = "center";
            }
        }
        e.start = optNumber(o, "start", 0, path + ".start", c);
        if (e.start < 0) {
            c.error(path + ".start", "Must not be negative");
        } else if (e.start >= scene.duration && scene.duration > 0) {
            c.warn(path + ".start", "Starts at or after the end of the scene, so it will never be visible");
        }
        if (o.has("duration") && !o.isNull("duration")) {
            e.clipDuration = optNumber(o, "duration", -1, path + ".duration", c);
            if (e.clipDuration <= 0) {
                c.error(path + ".duration", "Must be greater than 0");
                e.clipDuration = -1;
            }
        }
        e.visible = optBoolean(o, "visible", true, path + ".visible", c);
        e.locked = optBoolean(o, "locked", false, path + ".locked", c);

        if (o.has("animations")) {
            JSONArray anims = o.optJSONArray("animations");
            if (anims == null) {
                c.error(path + ".animations", "Must be an array");
            } else if (anims.length() > MAX_ANIMATIONS_PER_ELEMENT) {
                c.error(path + ".animations", "At most " + MAX_ANIMATIONS_PER_ELEMENT + " animations per element");
            } else {
                for (int i = 0; i < anims.length(); i++) {
                    String ap = path + ".animations[" + i + "]";
                    JSONObject ao = anims.optJSONObject(i);
                    if (ao == null) {
                        c.error(ap, "Must be an object");
                        continue;
                    }
                    PropertyAnimation a = parseAnimation(ao, ap, scene, c);
                    if (a != null) {
                        e.animations.add(a);
                    }
                }
            }
        }
        return e;
    }

    private static PropertyAnimation parseAnimation(JSONObject o, String path, Scene scene, Context c) {
        warnUnknown(o, ANIMATION_KEYS, path, c);
        String property = optString(o, "property", null, path + ".property", c);
        if (property == null) {
            c.error(path + ".property", "Required");
            return null;
        }
        if (!AnimatableProperty.isSupported(property)) {
            c.error(path + ".property", "Unsupported property \"" + property + "\". Supported: "
                    + join(AnimatableProperty.NUMERIC) + ", " + join(AnimatableProperty.COLOR));
            return null;
        }
        PropertyAnimation a = new PropertyAnimation();
        a.property = property;
        if (!o.has("from") || !o.has("to")) {
            c.error(path, "Both \"from\" and \"to\" are required");
            return null;
        }
        if (a.isColor()) {
            a.fromColor = optColor(o, "from", 0, path + ".from", c);
            a.toColor = optColor(o, "to", 0, path + ".to", c);
        } else {
            a.from = optNumber(o, "from", 0, path + ".from", c);
            a.to = optNumber(o, "to", 0, path + ".to", c);
            if (AnimatableProperty.OPACITY.equals(property)) {
                if (a.from < 0 || a.from > 1 || a.to < 0 || a.to > 1) {
                    c.error(path, "Opacity values must be between 0 and 1");
                }
            }
        }
        a.start = optNumber(o, "start", 0, path + ".start", c);
        if (a.start < 0) {
            c.error(path + ".start", "Must not be negative");
        }
        if (!o.has("duration")) {
            c.error(path + ".duration", "Required (seconds)");
        } else {
            a.duration = optNumber(o, "duration", 1, path + ".duration", c);
            if (a.duration <= 0) {
                c.error(path + ".duration", "Must be greater than 0");
            }
        }
        String easing = optString(o, "easing", "linear", path + ".easing", c);
        a.easing = Easing.fromJson(easing);
        if (a.easing == null) {
            c.error(path + ".easing", "Unknown easing \"" + easing + "\". Supported: linear, ease_in, ease_out, ease_in_out");
            a.easing = Easing.LINEAR;
        }
        if (scene.duration > 0 && a.end() > scene.duration + EPSILON) {
            c.warn(path, "Ends at " + fmt(a.end()) + "s, after the scene ends (" + fmt(scene.duration)
                    + "s); the remainder will not be shown");
        }
        return a;
    }

    // ------------------------------------------------------------------ serialization

    public static String toJsonString(Project p, int indent) {
        try {
            JSONObject o = toJson(p);
            return indent > 0 ? o.toString(indent) : o.toString();
        } catch (JSONException e) {
            throw new IllegalStateException("Could not serialize project", e);
        }
    }

    public static JSONObject toJson(Project p) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("version", Project.SCHEMA_VERSION);

        JSONObject meta = new JSONObject();
        if (p.id != null) {
            meta.put("id", p.id);
        }
        if (p.name != null) {
            meta.put("name", p.name);
        }
        meta.put("created", p.createdAt);
        meta.put("modified", p.modifiedAt);
        root.put("meta", meta);

        JSONObject settings = new JSONObject();
        settings.put("width", p.settings.width);
        settings.put("height", p.settings.height);
        settings.put("fps", p.settings.fps);
        settings.put("duration", num(p.durationSeconds()));
        root.put("settings", settings);

        JSONArray scenes = new JSONArray();
        for (Scene s : p.scenes) {
            scenes.put(sceneToJson(s));
        }
        root.put("scenes", scenes);
        return root;
    }

    private static JSONObject sceneToJson(Scene s) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", s.id);
        if (s.name != null) {
            o.put("name", s.name);
        }
        o.put("duration", num(s.duration));
        o.put("background", Colors.toHex(s.background));
        JSONArray els = new JSONArray();
        for (Element e : s.elements) {
            els.put(elementToJson(e));
        }
        o.put("elements", els);
        return o;
    }

    private static JSONObject elementToJson(Element e) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", e.id);
        o.put("type", e.type.jsonName());
        if (e.name != null) {
            o.put("name", e.name);
        }
        o.put("x", num(e.x));
        o.put("y", num(e.y));
        switch (e.type) {
            case CIRCLE:
                o.put("radius", num(e.radius));
                break;
            case SQUARE:
                o.put("size", num(e.width));
                break;
            case LINE:
                o.put("width", num(e.width));
                break;
            case TEXT:
                o.put("width", num(e.width));
                if (e.height > 0) {
                    o.put("height", num(e.height));
                }
                break;
            default:
                o.put("width", num(e.width));
                o.put("height", num(e.height));
                break;
        }
        if (e.rotation != 0) {
            o.put("rotation", num(e.rotation));
        }
        if (e.scale != 1) {
            o.put("scale", num(e.scale));
        }
        if (e.opacity != 1) {
            o.put("opacity", num(e.opacity));
        }
        if (e.type != ElementType.LINE) {
            o.put("fill", e.hasFill ? Colors.toHex(e.fill) : "none");
        }
        if (e.hasStroke) {
            o.put("stroke", Colors.toHex(e.stroke));
            o.put("strokeWidth", num(e.strokeWidth));
        }
        if (e.type == ElementType.ROUNDED_RECTANGLE || e.cornerRadius > 0) {
            o.put("cornerRadius", num(e.cornerRadius));
        }
        if (e.type == ElementType.POLYGON) {
            o.put("sides", e.sides);
        }
        if (e.type == ElementType.STAR) {
            o.put("points", e.sides);
            o.put("innerRatio", num(e.innerRatio));
        }
        if (e.type == ElementType.PATH) {
            o.put("path", e.pathData);
        }
        if (e.type == ElementType.TEXT) {
            o.put("text", e.text);
            o.put("fontSize", num(e.fontSize));
            o.put("fontWeight", e.bold ? "bold" : "normal");
            o.put("align", e.align);
            if (!FontFamilies.DEFAULT.equals(e.fontFamily)) {
                o.put("fontFamily", e.fontFamily);
            }
            if (e.italic) {
                o.put("fontStyle", "italic");
            }
            if (e.letterSpacing != 0) {
                o.put("letterSpacing", num(e.letterSpacing));
            }
            if (e.lineSpacing != 1) {
                o.put("lineHeight", num(e.lineSpacing));
            }
            if (e.hasBackground) {
                o.put("textBackground", Colors.toHex(e.background));
            }
        }
        if (e.start != 0) {
            o.put("start", num(e.start));
        }
        if (e.clipDuration >= 0) {
            o.put("duration", num(e.clipDuration));
        }
        if (!e.visible) {
            o.put("visible", false);
        }
        if (e.locked) {
            o.put("locked", true);
        }
        if (!e.animations.isEmpty()) {
            JSONArray anims = new JSONArray();
            for (PropertyAnimation a : e.animations) {
                JSONObject ao = new JSONObject();
                ao.put("property", a.property);
                if (a.isColor()) {
                    ao.put("from", Colors.toHex(a.fromColor));
                    ao.put("to", Colors.toHex(a.toColor));
                } else {
                    ao.put("from", num(a.from));
                    ao.put("to", num(a.to));
                }
                ao.put("start", num(a.start));
                ao.put("duration", num(a.duration));
                ao.put("easing", a.easing.jsonName());
                anims.put(ao);
            }
            o.put("animations", anims);
        }
        return o;
    }

    /** Writes whole numbers as integers so files stay readable. */
    private static Object num(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e12) {
            return (long) v;
        }
        return Math.round(v * 10000.0) / 10000.0;
    }

    // ------------------------------------------------------------------ helpers

    private static String optString(JSONObject o, String key, String def, String path, Context c) {
        if (!o.has(key) || o.isNull(key)) {
            return def;
        }
        Object v = o.opt(key);
        if (v instanceof String) {
            return (String) v;
        }
        c.error(path, "Must be a string");
        return def;
    }

    private static double optNumber(JSONObject o, String key, double def, String path, Context c) {
        if (!o.has(key) || o.isNull(key)) {
            return def;
        }
        Object v = o.opt(key);
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                c.error(path, "Must be a finite number");
                return def;
            }
            return d;
        }
        c.error(path, "Must be a number");
        return def;
    }

    private static int requiredInt(JSONObject o, String key, String path, Context c, int def) {
        if (!o.has(key)) {
            c.error(path, "Required");
            return def;
        }
        double d = optNumber(o, key, def, path, c);
        if (d != Math.floor(d)) {
            c.error(path, "Must be a whole number");
        }
        return (int) d;
    }

    private static boolean optBoolean(JSONObject o, String key, boolean def, String path, Context c) {
        if (!o.has(key) || o.isNull(key)) {
            return def;
        }
        Object v = o.opt(key);
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        c.error(path, "Must be true or false");
        return def;
    }

    private static int optColor(JSONObject o, String key, int def, String path, Context c) {
        if (!o.has(key) || o.isNull(key)) {
            return def;
        }
        Object v = o.opt(key);
        if (!(v instanceof String)) {
            c.error(path, "Must be a color string like \"#FFAA00\"");
            return def;
        }
        try {
            return Colors.parse((String) v);
        } catch (IllegalArgumentException e) {
            c.error(path, e.getMessage());
            return def;
        }
    }

    private static void positive(double v, String path, Context c) {
        if (v <= 0) {
            c.error(path, "Must be greater than 0");
        }
    }

    private static void checkRange(int v, int min, int max, String path, Context c) {
        if (v < min || v > max) {
            c.error(path, "Must be between " + min + " and " + max + " (got " + v + ")");
        }
    }

    private static void warnUnknown(JSONObject o, Set<String> known, String path, Context c) {
        Iterator<String> keys = o.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            if (!known.contains(k)) {
                c.warn(path.length() == 0 ? k : path + "." + k, "Unknown key ignored");
            }
        }
    }

    private static String supportedTypes() {
        StringBuilder b = new StringBuilder();
        for (ElementType t : ElementType.values()) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(t.jsonName());
        }
        return b.toString();
    }

    private static String join(List<String> items) {
        StringBuilder b = new StringBuilder();
        for (String s : items) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(s);
        }
        return b.toString();
    }

    private static String fmt(double d) {
        if (d == Math.rint(d)) {
            return String.valueOf((long) d);
        }
        return String.format(Locale.US, "%.2f", d);
    }

    private static Set<String> setOf(String... items) {
        return new HashSet<String>(Arrays.asList(items));
    }

    /** Mutable state for one parse. */
    private static final class Context {
        final java.util.ArrayList<ValidationIssue> issues = new java.util.ArrayList<ValidationIssue>();
        final Set<String> sceneIds = new HashSet<String>();
        final Set<String> elementIds = new HashSet<String>();
        private boolean errors;

        void error(String path, String message) {
            errors = true;
            issues.add(new ValidationIssue(ValidationIssue.Severity.ERROR, path, message));
        }

        void warn(String path, String message) {
            issues.add(new ValidationIssue(ValidationIssue.Severity.WARNING, path, message));
        }

        boolean hasErrors() {
            return errors;
        }

        ParseResult result(Project p) {
            return new ParseResult(p, issues);
        }
    }
}
