package com.angrydino.motiongraphics.editor;

import com.angrydino.motiongraphics.engine.AnimationEvaluator;
import com.angrydino.motiongraphics.engine.ElementState;
import com.angrydino.motiongraphics.engine.Timeline;
import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Easing;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.Scene;

import java.util.ArrayList;
import java.util.List;

/**
 * Editing state and every editing command. It owns the working copy of the project, the
 * selection, the playhead and the undo/redo history, and has no dependency on Android views, so
 * all of it is covered by plain unit tests.
 *
 * <p>Undo works on snapshots (deep copies of the project). A gesture such as a drag is wrapped in
 * {@link #beginGesture()} / {@link #endGesture()} so it records one undo step, not one per frame.
 * Every command leaves the project valid for {@code ProjectJson}; values are clamped, not rejected.
 * Locked elements ignore edits.
 */
public final class EditorSession {

    public static final int MAX_UNDO = 100;
    public static final double MIN_SCENE_SECONDS = 0.5;
    public static final double MAX_SCENE_SECONDS = 600;

    public interface Listener {
        /** The project content changed (including undo and redo). */
        void onDocumentChanged();

        void onSelectionChanged();

        /** The playhead moved or the active scene changed. */
        void onPlayheadChanged();
    }

    public interface ElementEdit {
        void apply(Element e);
    }

    private Project project;
    private final List<Project> undo = new ArrayList<Project>();
    private final List<Project> redo = new ArrayList<Project>();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private String selectedId;
    private int sceneIndex;
    private double playhead;
    private int revision;
    private boolean inGesture;
    private boolean gestureRecorded;

    public EditorSession(Project project) {
        this.project = project;
    }

    // ------------------------------------------------------------------ listeners

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    private void fireDocument() {
        revision++;
        for (Listener l : new ArrayList<Listener>(listeners)) {
            l.onDocumentChanged();
        }
    }

    private void fireSelection() {
        for (Listener l : new ArrayList<Listener>(listeners)) {
            l.onSelectionChanged();
        }
    }

    private void firePlayhead() {
        for (Listener l : new ArrayList<Listener>(listeners)) {
            l.onPlayheadChanged();
        }
    }

    // ------------------------------------------------------------------ state

    public Project getProject() {
        return project;
    }

    /** Increases with every document change; autosave compares it with the last saved value. */
    public int getRevision() {
        return revision;
    }

    public int getSceneIndex() {
        return sceneIndex;
    }

    public Scene currentScene() {
        return project.scenes.get(sceneIndex);
    }

    public double getPlayhead() {
        return playhead;
    }

    /** Playhead relative to the start of the current scene. */
    public double localTime() {
        return Math.max(0, playhead - Timeline.sceneStart(project, sceneIndex));
    }

    /** Half a frame: the distance within which two times count as the same keyframe. */
    public double keyTolerance() {
        return 0.5 / project.settings.fps;
    }

    public String getSelectedId() {
        return selectedId;
    }

    public Element selected() {
        return selectedId == null ? null : findInCurrentScene(selectedId);
    }

    public Element findInCurrentScene(String id) {
        if (id == null) {
            return null;
        }
        for (Element e : currentScene().elements) {
            if (id.equals(e.id)) {
                return e;
            }
        }
        return null;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    // ------------------------------------------------------------------ playhead and selection

    public void setPlayhead(double seconds) {
        double total = project.durationSeconds();
        double t = Math.max(0, Math.min(seconds, total));
        Timeline.Position pos = new Timeline.Position();
        Timeline.locate(project, t, pos);
        boolean sceneChanged = pos.sceneIndex != sceneIndex;
        playhead = t;
        sceneIndex = pos.sceneIndex;
        if (sceneChanged && selected() == null && selectedId != null) {
            selectedId = null;
            fireSelection();
        }
        firePlayhead();
    }

    /** Moves the playhead by whole frames. */
    public void stepFrames(int frames) {
        double dt = frames / (double) project.settings.fps;
        setPlayhead(Math.round((playhead + dt) * project.settings.fps) / (double) project.settings.fps);
    }

    public void selectScene(int index) {
        int i = Math.max(0, Math.min(index, project.scenes.size() - 1));
        setPlayhead(Timeline.sceneStart(project, i));
    }

    public void select(String id) {
        if (id == null ? selectedId == null : id.equals(selectedId)) {
            return;
        }
        selectedId = id;
        fireSelection();
    }

    // ------------------------------------------------------------------ undo / redo

    public void beginGesture() {
        inGesture = true;
        gestureRecorded = false;
    }

    public void endGesture() {
        inGesture = false;
        gestureRecorded = false;
    }

    private void checkpoint() {
        if (inGesture) {
            if (gestureRecorded) {
                return;
            }
            gestureRecorded = true;
        }
        undo.add(project.copy());
        if (undo.size() > MAX_UNDO) {
            undo.remove(0);
        }
        redo.clear();
    }

    public boolean undo() {
        if (undo.isEmpty()) {
            return false;
        }
        redo.add(project.copy());
        restore(undo.remove(undo.size() - 1));
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) {
            return false;
        }
        undo.add(project.copy());
        restore(redo.remove(redo.size() - 1));
        return true;
    }

    private void restore(Project snapshot) {
        // Keep identity fields that autosave stamps (modifiedAt, id).
        snapshot.id = project.id;
        snapshot.createdAt = project.createdAt;
        snapshot.modifiedAt = project.modifiedAt;
        project = snapshot;
        inGesture = false;
        sceneIndex = Math.min(sceneIndex, project.scenes.size() - 1);
        double total = project.durationSeconds();
        if (playhead > total) {
            playhead = total;
        }
        Timeline.Position pos = new Timeline.Position();
        Timeline.locate(project, playhead, pos);
        sceneIndex = pos.sceneIndex;
        if (selectedId != null && findInCurrentScene(selectedId) == null) {
            selectedId = null;
            fireSelection();
        }
        fireDocument();
        firePlayhead();
    }

    // ------------------------------------------------------------------ elements

    /** Adds an element on top of the current scene's layers, starting at the playhead, and selects it. */
    public Element addElement(Element e) {
        checkpoint();
        e.id = uniqueId(e.type.jsonName());
        if (e.name == null) {
            e.name = defaultName(e);
        }
        Scene s = currentScene();
        double local = localTime();
        if (local < s.duration - MIN_SCENE_SECONDS / 2) {
            e.start = local;
        }
        s.elements.add(e);
        selectedId = e.id;
        fireDocument();
        fireSelection();
        return e;
    }

    public boolean deleteSelected() {
        Element e = selected();
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        currentScene().elements.remove(e);
        selectedId = null;
        fireDocument();
        fireSelection();
        return true;
    }

    public Element duplicateSelected() {
        Element e = selected();
        if (e == null) {
            return null;
        }
        checkpoint();
        Element c = e.copy();
        c.id = uniqueId(e.type.jsonName());
        c.name = e.name == null ? null : e.name + " copy";
        c.locked = false;
        c.x += 30;
        c.y += 30;
        // Animated positions move with the copy so it stays offset during playback.
        for (int i = 0; i < c.animations.size(); i++) {
            if (AnimatableProperty.X.equals(c.animations.get(i).property)) {
                c.animations.get(i).from += 30;
                c.animations.get(i).to += 30;
            } else if (AnimatableProperty.Y.equals(c.animations.get(i).property)) {
                c.animations.get(i).from += 30;
                c.animations.get(i).to += 30;
            }
        }
        Scene s = currentScene();
        s.elements.add(s.elements.indexOf(e) + 1, c);
        selectedId = c.id;
        fireDocument();
        fireSelection();
        return c;
    }

    /** Runs a non-animated edit on one element (text, style, shape options). Ignored if locked. */
    public boolean edit(String id, ElementEdit edit) {
        Element e = findInCurrentScene(id);
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        edit.apply(e);
        fireDocument();
        return true;
    }

    /**
     * Sets an animatable numeric property at the playhead. If the property already has keyframes,
     * a keyframe is written at the playhead; otherwise the base value changes.
     */
    public boolean setNumber(String id, String property, double value) {
        Element e = findInCurrentScene(id);
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        applyNumber(e, property, value);
        fireDocument();
        return true;
    }

    public boolean setColor(String id, String property, int color) {
        Element e = findInCurrentScene(id);
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        if (Keyframes.isAnimated(e, property)) {
            Keyframes.setColorKey(e, property, localTime(), color, Easing.EASE_IN_OUT, keyTolerance());
        } else {
            Keyframes.setBaseColor(e, property, color);
        }
        if (AnimatableProperty.STROKE.equals(property) && !e.hasStroke) {
            e.hasStroke = true;
            if (e.strokeWidth <= 0) {
                e.strokeWidth = 4;
            }
        }
        if (AnimatableProperty.FILL.equals(property)) {
            e.hasFill = true;
        }
        fireDocument();
        return true;
    }

    private void applyNumber(Element e, String property, double value) {
        double v = clampProperty(property, value);
        if (Keyframes.isAnimated(e, property)) {
            Keyframes.setNumberKey(e, property, localTime(), v, Easing.EASE_IN_OUT, keyTolerance());
        } else {
            Keyframes.setBase(e, property, v);
        }
        if (AnimatableProperty.STROKE_WIDTH.equals(property)) {
            e.hasStroke = e.hasStroke || v > 0;
        }
    }

    static double clampProperty(String property, double v) {
        if (AnimatableProperty.OPACITY.equals(property)) {
            return Math.max(0, Math.min(1, v));
        }
        if (AnimatableProperty.SCALE.equals(property)) {
            return Math.max(0.01, v);
        }
        if (AnimatableProperty.WIDTH.equals(property) || AnimatableProperty.HEIGHT.equals(property)
                || AnimatableProperty.RADIUS.equals(property)) {
            return Math.max(1, v);
        }
        if (AnimatableProperty.STROKE_WIDTH.equals(property)) {
            return Math.max(0, v);
        }
        return v;
    }

    /** Moves the selected element's center to (x, y). Intended for use inside a gesture. */
    public boolean moveSelectedTo(double x, double y) {
        Element e = selected();
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        applyNumber(e, AnimatableProperty.X, x);
        applyNumber(e, AnimatableProperty.Y, y);
        fireDocument();
        return true;
    }

    public boolean rotateSelectedTo(double degrees) {
        Element e = selected();
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        applyNumber(e, AnimatableProperty.ROTATION, degrees);
        fireDocument();
        return true;
    }

    /**
     * Resizes the selected element to the given unscaled half sizes, using the element type's own
     * size fields: circles use radius, squares keep equal sides, lines only change length and text
     * scales its font size with its width.
     */
    public boolean resizeSelected(double halfW, double halfH) {
        Element e = selected();
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        double w = Math.max(1, halfW * 2);
        double h = Math.max(1, halfH * 2);
        switch (e.type) {
            case CIRCLE:
                applyNumber(e, AnimatableProperty.RADIUS, Math.max(halfW, halfH));
                break;
            case SQUARE: {
                double side = Math.max(w, h);
                applyNumber(e, AnimatableProperty.WIDTH, side);
                applyNumber(e, AnimatableProperty.HEIGHT, side);
                break;
            }
            case LINE:
                applyNumber(e, AnimatableProperty.WIDTH, w);
                break;
            case TEXT: {
                double factor = w / Math.max(1, e.width);
                e.fontSize = Math.max(1, Math.min(1000, e.fontSize * factor));
                applyNumber(e, AnimatableProperty.WIDTH, w);
                break;
            }
            default:
                applyNumber(e, AnimatableProperty.WIDTH, w);
                applyNumber(e, AnimatableProperty.HEIGHT, h);
                break;
        }
        fireDocument();
        return true;
    }

    /** Evaluated state of an element at the playhead. */
    public ElementState stateOf(Element e) {
        ElementState s = new ElementState();
        AnimationEvaluator.evaluate(e, localTime(), s);
        return s;
    }

    // ------------------------------------------------------------------ keyframes

    /** Properties edited together under one keyframe button. */
    public static String[] keyGroup(String group) {
        if ("position".equals(group)) {
            return new String[]{AnimatableProperty.X, AnimatableProperty.Y};
        }
        return new String[]{group};
    }

    public boolean hasKeyAtPlayhead(Element e, String group) {
        String[] props = keyGroup(group);
        return Keyframes.hasKeyAt(e, props[0], localTime(), keyTolerance());
    }

    /** Records the current evaluated value of the group as a keyframe at the playhead. */
    public boolean addKeyframe(String id, String group) {
        Element e = findInCurrentScene(id);
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        double t = localTime();
        ElementState s = stateOf(e);
        String[] props = keyGroup(group);
        for (String p : props) {
            if (AnimatableProperty.isColor(p)) {
                int c = AnimatableProperty.FILL.equals(p) ? s.fill : s.stroke;
                forceColorKey(e, p, t, c);
            } else {
                forceNumberKey(e, p, t, valueOf(s, p));
            }
        }
        fireDocument();
        return true;
    }

    public boolean removeKeyframe(String id, String group) {
        Element e = findInCurrentScene(id);
        if (e == null || e.locked) {
            return false;
        }
        checkpoint();
        boolean removed = false;
        for (String p : keyGroup(group)) {
            removed |= Keyframes.removeKeyAt(e, p, localTime(), keyTolerance());
        }
        fireDocument();
        return removed;
    }

    private void forceNumberKey(Element e, String p, double t, double value) {
        if (!Keyframes.isAnimated(e, p) && t <= keyTolerance()) {
            // A single key at time 0 on a static property cannot form a tween; give it a second,
            // later key so the keyframe is real and visible on the timeline.
            double end = Math.min(currentScene().duration, 1.0);
            Keyframes.setNumberKey(e, p, end, value, Easing.EASE_IN_OUT, keyTolerance());
            Keyframes.setNumberKey(e, p, 0, value, Easing.EASE_IN_OUT, keyTolerance());
            return;
        }
        Keyframes.setNumberKey(e, p, t, value, Easing.EASE_IN_OUT, keyTolerance());
    }

    private void forceColorKey(Element e, String p, double t, int color) {
        if (!Keyframes.isAnimated(e, p) && t <= keyTolerance()) {
            double end = Math.min(currentScene().duration, 1.0);
            Keyframes.setColorKey(e, p, end, color, Easing.EASE_IN_OUT, keyTolerance());
            Keyframes.setColorKey(e, p, 0, color, Easing.EASE_IN_OUT, keyTolerance());
            return;
        }
        Keyframes.setColorKey(e, p, t, color, Easing.EASE_IN_OUT, keyTolerance());
    }

    private static double valueOf(ElementState s, String p) {
        if (AnimatableProperty.X.equals(p)) {
            return s.x;
        }
        if (AnimatableProperty.Y.equals(p)) {
            return s.y;
        }
        if (AnimatableProperty.SCALE.equals(p)) {
            return s.scale;
        }
        if (AnimatableProperty.ROTATION.equals(p)) {
            return s.rotation;
        }
        if (AnimatableProperty.OPACITY.equals(p)) {
            return s.opacity;
        }
        if (AnimatableProperty.WIDTH.equals(p)) {
            return s.width;
        }
        if (AnimatableProperty.HEIGHT.equals(p)) {
            return s.height;
        }
        if (AnimatableProperty.RADIUS.equals(p)) {
            return s.radius;
        }
        return s.strokeWidth;
    }

    // ------------------------------------------------------------------ layers

    public boolean rename(String id, String name) {
        Element e = findInCurrentScene(id);
        if (e == null) {
            return false;
        }
        String n = name == null ? "" : name.trim();
        if (n.length() > 80) {
            n = n.substring(0, 80);
        }
        checkpoint();
        e.name = n.length() == 0 ? null : n;
        fireDocument();
        return true;
    }

    public boolean setVisible(String id, boolean visible) {
        Element e = findInCurrentScene(id);
        if (e == null || e.visible == visible) {
            return false;
        }
        checkpoint();
        e.visible = visible;
        fireDocument();
        return true;
    }

    public boolean setLocked(String id, boolean locked) {
        Element e = findInCurrentScene(id);
        if (e == null || e.locked == locked) {
            return false;
        }
        checkpoint();
        e.locked = locked;
        fireDocument();
        return true;
    }

    /**
     * Moves a layer in the element list (index 0 is the bottom layer).
     */
    public boolean moveLayer(int from, int to) {
        List<Element> list = currentScene().elements;
        if (from < 0 || to < 0 || from >= list.size() || to >= list.size() || from == to) {
            return false;
        }
        checkpoint();
        Element e = list.remove(from);
        list.add(to, e);
        fireDocument();
        return true;
    }

    // ------------------------------------------------------------------ clips

    /** Sets the clip range of an element, clamped to the scene. Duration null means "until scene end". */
    public boolean setClip(String id, double start, Double duration) {
        Element e = findInCurrentScene(id);
        if (e == null || e.locked) {
            return false;
        }
        double sceneLen = currentScene().duration;
        double s = Math.max(0, Math.min(start, sceneLen - 0.05));
        Double d = duration;
        if (d != null) {
            d = Math.max(0.05, Math.min(d, sceneLen - s));
            if (s + d >= sceneLen - 1e-6) {
                d = null;
            }
        }
        if (s == e.start && ((d == null && e.clipDuration < 0) || (d != null && d == e.clipDuration))) {
            return false;
        }
        checkpoint();
        e.start = s;
        e.clipDuration = d == null ? -1 : d;
        fireDocument();
        return true;
    }

    // ------------------------------------------------------------------ scenes

    public Scene addScene(int background) {
        checkpoint();
        Scene s = new Scene();
        s.id = uniqueSceneId();
        s.name = "Scene " + (project.scenes.size() + 1);
        s.duration = 5;
        s.background = background;
        project.scenes.add(sceneIndex + 1, s);
        fireDocument();
        selectScene(sceneIndex + 1);
        return s;
    }

    public boolean duplicateScene() {
        checkpoint();
        Scene copy = currentScene().copy();
        copy.id = uniqueSceneId();
        copy.name = copy.name == null ? null : copy.name + " copy";
        project.scenes.add(sceneIndex + 1, copy);
        for (Element e : copy.elements) {
            e.id = uniqueId(e.type.jsonName());
        }
        fireDocument();
        selectScene(sceneIndex + 1);
        return true;
    }

    public boolean deleteScene() {
        if (project.scenes.size() <= 1) {
            return false;
        }
        checkpoint();
        project.scenes.remove(sceneIndex);
        selectedId = null;
        int next = Math.min(sceneIndex, project.scenes.size() - 1);
        fireDocument();
        fireSelection();
        selectScene(next);
        return true;
    }

    public boolean moveScene(int delta) {
        int to = sceneIndex + delta;
        if (to < 0 || to >= project.scenes.size()) {
            return false;
        }
        checkpoint();
        Scene s = project.scenes.remove(sceneIndex);
        project.scenes.add(to, s);
        fireDocument();
        selectScene(to);
        return true;
    }

    public boolean setSceneDuration(double seconds) {
        double d = Math.max(MIN_SCENE_SECONDS, Math.min(MAX_SCENE_SECONDS, seconds));
        Scene s = currentScene();
        if (d == s.duration) {
            return false;
        }
        checkpoint();
        s.duration = d;
        // Clips that now start after the end are pulled back so they remain visible.
        for (Element e : s.elements) {
            if (e.start > d - 0.05) {
                e.start = Math.max(0, d - 0.05);
            }
            if (e.clipDuration >= 0 && e.start + e.clipDuration >= d) {
                e.clipDuration = -1;
            }
        }
        fireDocument();
        firePlayhead();
        return true;
    }

    public boolean setSceneBackground(int color) {
        checkpoint();
        currentScene().background = color;
        fireDocument();
        return true;
    }

    public boolean renameScene(String name) {
        checkpoint();
        String n = name == null ? "" : name.trim();
        currentScene().name = n.length() == 0 ? null : n;
        fireDocument();
        return true;
    }

    public void renameProject(String name) {
        String n = name == null ? "" : name.trim();
        if (n.length() == 0 || n.equals(project.name)) {
            return;
        }
        checkpoint();
        project.name = n.length() > 120 ? n.substring(0, 120) : n;
        fireDocument();
    }

    // ------------------------------------------------------------------ ids

    private String uniqueId(String prefix) {
        int n = 1;
        while (true) {
            String id = prefix + "_" + n;
            if (!idInUse(id)) {
                return id;
            }
            n++;
        }
    }

    private boolean idInUse(String id) {
        for (Scene s : project.scenes) {
            for (Element e : s.elements) {
                if (id.equals(e.id)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String uniqueSceneId() {
        int n = project.scenes.size() + 1;
        while (true) {
            String id = "scene_" + n;
            boolean used = false;
            for (Scene s : project.scenes) {
                if (id.equals(s.id)) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                return id;
            }
            n++;
        }
    }

    private String defaultName(Element e) {
        int count = 1;
        for (Element o : currentScene().elements) {
            if (o.type == e.type) {
                count++;
            }
        }
        String base = e.type == ElementType.TEXT ? "Text" : label(e.type);
        return base + " " + count;
    }

    private static String label(ElementType t) {
        String n = t.jsonName().replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
