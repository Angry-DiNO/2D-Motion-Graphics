package com.angrydino.motiongraphics.schema;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;

import org.junit.Test;

public class ProjectJsonTest {

    private static final String SPEC = "{\"version\":1,\"settings\":{\"width\":1080,\"height\":1920,"
            + "\"fps\":30,\"duration\":15},\"scenes\":[{\"id\":\"scene_1\",\"duration\":5,"
            + "\"background\":\"#101820\",\"elements\":[{\"id\":\"circle_1\",\"type\":\"circle\","
            + "\"x\":540,\"y\":800,\"radius\":100,\"fill\":\"#FFD700\",\"animations\":[{\"property\":"
            + "\"opacity\",\"from\":0,\"to\":1,\"start\":0,\"duration\":1}]}]}]}";

    @Test
    public void parsesTheSpecExample() {
        ParseResult r = ProjectJson.parse(SPEC);
        assertTrue(r.describeErrors(10), r.isValid());
        Project p = r.getProject();
        assertEquals(1080, p.settings.width);
        assertEquals(1920, p.settings.height);
        assertEquals(1, p.scenes.size());
        Element e = p.scenes.get(0).elements.get(0);
        assertEquals(ElementType.CIRCLE, e.type);
        assertEquals(100, e.radius, 0);
        assertEquals(0xFFFFD700, e.fill);
        assertEquals(1, e.animations.size());
        // Declared 15s but only one 5s scene: reported as a warning, not an error.
        assertEquals(1, r.getWarnings().size());
    }

    @Test
    public void roundTripKeepsContent() {
        Project p = ProjectJson.parse(SPEC).getProject();
        p.id = "abc";
        p.name = "Demo";
        String text = ProjectJson.toJsonString(p, 2);
        ParseResult again = ProjectJson.parse(text);
        assertTrue(again.describeErrors(10), again.isValid());
        Project q = again.getProject();
        assertEquals("abc", q.id);
        assertEquals("Demo", q.name);
        Element e = q.scenes.get(0).elements.get(0);
        assertEquals(540, e.x, 0);
        assertEquals(0xFFFFD700, e.fill);
        assertEquals("opacity", e.animations.get(0).property);
        assertTrue(again.getWarnings().isEmpty());
    }

    @Test
    public void rejectsInvalidJson() {
        ParseResult r = ProjectJson.parse("{not json");
        assertFalse(r.isValid());
        assertNull(r.getProject());
        assertTrue(r.getErrors().get(0).message.startsWith("Invalid JSON"));
    }

    @Test
    public void rejectsEmptyAndNonObject() {
        assertFalse(ProjectJson.parse("").isValid());
        assertFalse(ProjectJson.parse("[1,2]").isValid());
    }

    @Test
    public void rejectsNewerVersion() {
        ParseResult r = ProjectJson.parse(SPEC.replace("\"version\":1", "\"version\":99"));
        assertFalse(r.isValid());
        assertEquals("version", r.getErrors().get(0).path);
    }

    @Test
    public void rejectsMissingVersion() {
        assertFalse(ProjectJson.parse(SPEC.replace("\"version\":1,", "")).isValid());
    }

    @Test
    public void reportsPathForBadColor() {
        ParseResult r = ProjectJson.parse(SPEC.replace("#FFD700", "gold"));
        assertFalse(r.isValid());
        assertEquals("scenes[0].elements[0].fill", r.getErrors().get(0).path);
    }

    @Test
    public void rejectsUnknownElementTypeAndProperty() {
        assertFalse(ProjectJson.parse(SPEC.replace("\"circle\"", "\"hexagon3d\"")).isValid());
        assertFalse(ProjectJson.parse(SPEC.replace("\"opacity\"", "\"shellCommand\"")).isValid());
    }

    @Test
    public void rejectsBadFpsAndNegativeDuration() {
        assertFalse(ProjectJson.parse(SPEC.replace("\"fps\":30", "\"fps\":25")).isValid());
        assertFalse(ProjectJson.parse(SPEC.replace("\"duration\":5,", "\"duration\":-1,")).isValid());
    }

    @Test
    public void rejectsOpacityOutOfRange() {
        assertFalse(ProjectJson.parse(SPEC.replace("\"to\":1,", "\"to\":2,")).isValid());
    }

    @Test
    public void rejectsDuplicateIds() {
        String dup = SPEC.replace("\"elements\":[{", "\"elements\":[{\"id\":\"circle_1\",\"type\":\"circle\"},{");
        ParseResult r = ProjectJson.parse(dup);
        assertFalse(r.isValid());
        assertTrue(r.describeErrors(5).contains("Duplicate element id"));
    }

    @Test
    public void unknownKeysAreWarningsOnly() {
        ParseResult r = ProjectJson.parse(SPEC.replace("\"radius\":100,", "\"radius\":100,\"glow\":3,"));
        assertTrue(r.isValid());
        boolean found = false;
        for (ValidationIssue i : r.getWarnings()) {
            if (i.message.contains("Unknown key")) {
                found = true;
            }
        }
        assertTrue(found);
    }

    @Test
    public void textElementRequiresText() {
        String json = "{\"version\":1,\"settings\":{\"width\":100,\"height\":100,\"fps\":24},"
                + "\"scenes\":[{\"id\":\"s\",\"duration\":1,\"elements\":[{\"id\":\"t\",\"type\":\"text\"}]}]}";
        assertFalse(ProjectJson.parse(json).isValid());
    }

    @Test
    public void pathElementValidatesData() {
        String ok = "{\"version\":1,\"settings\":{\"width\":100,\"height\":100,\"fps\":24},"
                + "\"scenes\":[{\"id\":\"s\",\"duration\":1,\"elements\":[{\"id\":\"p\",\"type\":\"path\","
                + "\"width\":50,\"height\":50,\"path\":\"M0,0 L50,0 L25,40 Z\"}]}]}";
        assertTrue(ProjectJson.parse(ok).isValid());
        assertFalse(ProjectJson.parse(ok.replace("M0,0", "X0,0")).isValid());
        assertFalse(ProjectJson.parse(ok.replace("L50,0", "L50,0 rm -rf")).isValid());
    }

    @Test
    public void lineUsesFillAsColor() {
        String json = "{\"version\":1,\"settings\":{\"width\":100,\"height\":100,\"fps\":24},"
                + "\"scenes\":[{\"id\":\"s\",\"duration\":1,\"elements\":[{\"id\":\"l\",\"type\":\"line\","
                + "\"width\":80,\"fill\":\"#FF0000\"}]}]}";
        ParseResult r = ProjectJson.parse(json);
        assertTrue(r.isValid());
        Element e = r.getProject().scenes.get(0).elements.get(0);
        assertTrue(e.hasStroke);
        assertEquals(0xFFFF0000, e.stroke);
        assertFalse(e.hasFill);
    }

    @Test
    public void colorAnimationParses() {
        String json = "{\"version\":1,\"settings\":{\"width\":100,\"height\":100,\"fps\":24},"
                + "\"scenes\":[{\"id\":\"s\",\"duration\":2,\"elements\":[{\"id\":\"c\",\"type\":\"circle\","
                + "\"animations\":[{\"property\":\"fill\",\"from\":\"#000\",\"to\":\"#FFFFFF\",\"duration\":1,"
                + "\"easing\":\"ease_in_out\"}]}]}]}";
        ParseResult r = ProjectJson.parse(json);
        assertTrue(r.describeErrors(5), r.isValid());
        assertNotNull(r.getProject().scenes.get(0).elements.get(0).animations.get(0).easing);
        assertEquals(0xFF000000, r.getProject().scenes.get(0).elements.get(0).animations.get(0).fromColor);
    }
}
