package com.angrydino.motiongraphics.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.ProjectSettings;
import com.angrydino.motiongraphics.model.Scene;
import com.angrydino.motiongraphics.schema.ParseResult;
import com.angrydino.motiongraphics.schema.ProjectJson;

import org.junit.Before;
import org.junit.Test;

public class EditorSessionTest {

    private EditorSession session;
    private int events;

    @Before
    public void setUp() {
        Project p = new Project();
        p.id = "p1";
        p.name = "Test";
        p.settings = new ProjectSettings(1000, 500, 30);
        Scene s = new Scene();
        s.id = "scene_1";
        s.duration = 4;
        p.scenes.add(s);
        session = new EditorSession(p);
        session.addListener(new EditorSession.Listener() {
            @Override
            public void onDocumentChanged() {
                events++;
            }

            @Override
            public void onSelectionChanged() {
            }

            @Override
            public void onPlayheadChanged() {
            }
        });
    }

    private Element add(ElementType type) {
        return session.addElement(ElementFactory.create(type, 500, 250, session.getProject().settings, 0xFFFF0000));
    }

    private void assertProjectValid() {
        String json = ProjectJson.toJsonString(session.getProject(), 0);
        ParseResult r = ProjectJson.parse(json);
        assertTrue(r.describeErrors(10), r.isValid());
    }

    @Test
    public void addSelectsAndAssignsUniqueIds() {
        Element a = add(ElementType.CIRCLE);
        Element b = add(ElementType.CIRCLE);
        assertEquals("circle_1", a.id);
        assertEquals("circle_2", b.id);
        assertEquals("circle_2", session.getSelectedId());
        assertEquals("Circle 2", b.name);
        assertProjectValid();
    }

    @Test
    public void everyElementTypeProducesAValidProject() {
        for (ElementType t : ElementType.values()) {
            add(t);
        }
        assertProjectValid();
        assertEquals(ElementType.values().length, session.currentScene().elements.size());
    }

    @Test
    public void undoRedoRestoresState() {
        add(ElementType.RECTANGLE);
        assertEquals(1, session.currentScene().elements.size());
        assertTrue(session.undo());
        assertEquals(0, session.currentScene().elements.size());
        assertNull(session.selected());
        assertTrue(session.redo());
        assertEquals(1, session.currentScene().elements.size());
        assertFalse(session.canRedo());
    }

    @Test
    public void newEditClearsRedo() {
        add(ElementType.RECTANGLE);
        session.undo();
        assertTrue(session.canRedo());
        add(ElementType.STAR);
        assertFalse(session.canRedo());
    }

    @Test
    public void gestureIsOneUndoStep() {
        Element e = add(ElementType.CIRCLE);
        session.beginGesture();
        for (int i = 1; i <= 20; i++) {
            session.moveSelectedTo(100 + i, 100 + i);
        }
        session.endGesture();
        assertEquals(120, e.x, 0);
        session.undo();
        Element back = session.findInCurrentScene(e.id);
        assertEquals(500, back.x, 0);
        session.undo();
        assertEquals(0, session.currentScene().elements.size());
    }

    @Test
    public void undoDepthIsCapped() {
        for (int i = 0; i < EditorSession.MAX_UNDO + 20; i++) {
            add(ElementType.SQUARE);
        }
        int undone = 0;
        while (session.undo()) {
            undone++;
        }
        assertEquals(EditorSession.MAX_UNDO, undone);
    }

    @Test
    public void lockedElementsIgnoreEdits() {
        Element e = add(ElementType.CIRCLE);
        session.setLocked(e.id, true);
        assertFalse(session.moveSelectedTo(1, 1));
        assertFalse(session.setNumber(e.id, AnimatableProperty.OPACITY, 0.5));
        assertFalse(session.deleteSelected());
        assertEquals(500, e.x, 0);
        session.setLocked(e.id, false);
        assertTrue(session.moveSelectedTo(1, 1));
    }

    @Test
    public void valuesAreClampedToValidRanges() {
        Element e = add(ElementType.CIRCLE);
        session.setNumber(e.id, AnimatableProperty.OPACITY, 7);
        assertEquals(1, e.opacity, 0);
        session.setNumber(e.id, AnimatableProperty.SCALE, -3);
        assertEquals(0.01, e.scale, 1e-9);
        session.setNumber(e.id, AnimatableProperty.RADIUS, 0);
        assertEquals(1, e.radius, 0);
        assertProjectValid();
    }

    @Test
    public void movingAnimatedPropertyWritesKeyframeNotBase() {
        Element e = add(ElementType.CIRCLE);
        e.start = 0;
        session.setPlayhead(0);
        session.addKeyframe(e.id, "position");
        session.setPlayhead(2);
        session.moveSelectedTo(800, 100);
        // Keyframes at 0 and 1 (from the initial add) plus the new one at 2.
        assertTrue(Keyframes.hasKeyAt(e, AnimatableProperty.X, 2, 0.01));
        assertEquals(500, e.x, 0);
        session.setPlayhead(2);
        assertEquals(800, session.stateOf(e).x, 1e-6);
        session.setPlayhead(0);
        assertEquals(500, session.stateOf(e).x, 1e-6);
        assertProjectValid();
    }

    @Test
    public void addAndRemoveKeyframeAtPlayhead() {
        Element e = add(ElementType.CIRCLE);
        session.setPlayhead(1);
        assertFalse(session.hasKeyAtPlayhead(e, AnimatableProperty.OPACITY));
        session.setNumber(e.id, AnimatableProperty.OPACITY, 0.2);
        assertFalse(Keyframes.isAnimated(e, AnimatableProperty.OPACITY));
        session.addKeyframe(e.id, AnimatableProperty.OPACITY);
        assertTrue(session.hasKeyAtPlayhead(e, AnimatableProperty.OPACITY));
        assertTrue(Keyframes.isAnimated(e, AnimatableProperty.OPACITY));
        assertTrue(session.removeKeyframe(e.id, AnimatableProperty.OPACITY));
        assertFalse(session.hasKeyAtPlayhead(e, AnimatableProperty.OPACITY));
        assertProjectValid();
    }

    @Test
    public void duplicateOffsetsAndCreatesNewId() {
        Element e = add(ElementType.STAR);
        Element c = session.duplicateSelected();
        assertNotNull(c);
        assertEquals(e.x + 30, c.x, 0);
        assertEquals("star_2", c.id);
        assertEquals(c.id, session.getSelectedId());
        assertEquals(2, session.currentScene().elements.size());
        assertProjectValid();
    }

    @Test
    public void layerReorderRenameVisibility() {
        Element a = add(ElementType.CIRCLE);
        Element b = add(ElementType.SQUARE);
        assertTrue(session.moveLayer(1, 0));
        assertEquals(b.id, session.currentScene().elements.get(0).id);
        assertFalse(session.moveLayer(0, 0));
        assertFalse(session.moveLayer(0, 9));
        session.rename(a.id, "  Sun  ");
        assertEquals("Sun", a.name);
        session.rename(a.id, "   ");
        assertNull(a.name);
        assertTrue(session.setVisible(a.id, false));
        assertFalse(a.visible);
        assertFalse(session.setVisible(a.id, false));
        assertProjectValid();
    }

    @Test
    public void clipTrimmingIsClampedToScene() {
        Element e = add(ElementType.CIRCLE);
        assertTrue(session.setClip(e.id, 1, 2.0));
        assertEquals(1, e.start, 0);
        assertEquals(2, e.clipDuration, 0);
        session.setClip(e.id, 1, 100.0);
        assertEquals(-1, e.clipDuration, 0);
        session.setClip(e.id, 99, null);
        assertEquals(3.95, e.start, 1e-9);
        assertProjectValid();
    }

    @Test
    public void clipRespectsPlayheadForActivity() {
        Element e = add(ElementType.CIRCLE);
        session.setClip(e.id, 1, 1.0);
        assertFalse(e.isActiveAt(0.5, 4));
        assertTrue(e.isActiveAt(1.5, 4));
        assertFalse(e.isActiveAt(2.5, 4));
    }

    @Test
    public void sceneOperations() {
        add(ElementType.CIRCLE);
        session.addScene(0xFF000000);
        assertEquals(2, session.getProject().scenes.size());
        assertEquals(1, session.getSceneIndex());
        assertEquals(4, session.getPlayhead(), 1e-9);
        session.duplicateScene();
        assertEquals(3, session.getProject().scenes.size());
        session.selectScene(0);
        session.duplicateScene();
        // Element ids stay unique across scenes, so the project still validates.
        assertProjectValid();
        assertTrue(session.moveScene(1));
        assertEquals(2, session.getSceneIndex());
        assertTrue(session.deleteScene());
        assertEquals(3, session.getProject().scenes.size());
        assertProjectValid();
    }

    @Test
    public void cannotDeleteLastScene() {
        assertFalse(session.deleteScene());
        assertEquals(1, session.getProject().scenes.size());
    }

    @Test
    public void sceneDurationChangeKeepsClipsVisible() {
        Element e = add(ElementType.CIRCLE);
        session.setClip(e.id, 3, 0.5);
        assertTrue(session.setSceneDuration(2));
        assertEquals(1.95, e.start, 1e-9);
        assertEquals(-1, e.clipDuration, 0);
        session.setSceneDuration(0);
        assertEquals(EditorSession.MIN_SCENE_SECONDS, session.currentScene().duration, 0);
        assertProjectValid();
    }

    @Test
    public void playheadFollowsScenesAndClamps() {
        session.addScene(0xFF000000);
        session.setPlayhead(1);
        assertEquals(0, session.getSceneIndex());
        session.setPlayhead(5);
        assertEquals(1, session.getSceneIndex());
        assertEquals(1, session.localTime(), 1e-9);
        session.setPlayhead(1000);
        assertEquals(9, session.getPlayhead(), 1e-9);
        session.setPlayhead(-3);
        assertEquals(0, session.getPlayhead(), 0);
    }

    @Test
    public void frameStepping() {
        session.setPlayhead(0);
        session.stepFrames(3);
        assertEquals(0.1, session.getPlayhead(), 1e-9);
        session.stepFrames(-10);
        assertEquals(0, session.getPlayhead(), 0);
    }

    @Test
    public void resizeUsesTypeSpecificFields() {
        Element c = add(ElementType.CIRCLE);
        session.resizeSelected(60, 40);
        assertEquals(60, c.radius, 0);
        Element sq = add(ElementType.SQUARE);
        session.resizeSelected(30, 50);
        assertEquals(100, sq.width, 0);
        assertEquals(100, sq.height, 0);
        Element r = add(ElementType.RECTANGLE);
        session.resizeSelected(80, 20);
        assertEquals(160, r.width, 0);
        assertEquals(40, r.height, 0);
        Element t = add(ElementType.TEXT);
        double before = t.fontSize;
        session.resizeSelected(t.width, 10);
        assertEquals(before * 2, t.fontSize, 1e-6);
        assertProjectValid();
    }

    @Test
    public void documentEventsFire() {
        int before = events;
        add(ElementType.ARROW);
        assertTrue(events > before);
        int rev = session.getRevision();
        session.undo();
        assertTrue(session.getRevision() > rev);
    }

    @Test
    public void colorEditAndStrokeFlags() {
        Element e = add(ElementType.RECTANGLE);
        session.setColor(e.id, AnimatableProperty.STROKE, 0xFF00FF00);
        assertTrue(e.hasStroke);
        assertEquals(0xFF00FF00, e.stroke);
        assertTrue(e.strokeWidth > 0);
        assertProjectValid();
    }
}
