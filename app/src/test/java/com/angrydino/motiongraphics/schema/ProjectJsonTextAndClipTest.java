package com.angrydino.motiongraphics.schema;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.Project;

import org.junit.Test;

/** Phase 2 additions to the schema: clip timing and richer text styling. */
public class ProjectJsonTextAndClipTest {

    private static String project(String elementJson) {
        return "{\"version\":1,\"settings\":{\"width\":1080,\"height\":1920,\"fps\":30},"
                + "\"scenes\":[{\"id\":\"s1\",\"duration\":5,\"background\":\"#000000\",\"elements\":["
                + elementJson + "]}]}";
    }

    private static final String TEXT = "{\"id\":\"t1\",\"type\":\"text\",\"x\":540,\"y\":900,\"text\":\"Hi\","
            + "\"fontSize\":80,\"fill\":\"#FFFFFF\"";

    @Test
    public void textStylingRoundTrips() {
        String json = project(TEXT + ",\"fontFamily\":\"serif\",\"fontStyle\":\"italic\","
                + "\"letterSpacing\":0.25,\"lineHeight\":1.5,\"textBackground\":\"#112233\"}");
        ParseResult r = ProjectJson.parse(json);
        assertTrue(r.describeErrors(10), r.isValid());
        Element e = r.getProject().scenes.get(0).elements.get(0);
        assertEquals("serif", e.fontFamily);
        assertTrue(e.italic);
        assertEquals(0.25, e.letterSpacing, 1e-9);
        assertEquals(1.5, e.lineSpacing, 1e-9);
        assertTrue(e.hasBackground);
        assertEquals(0xFF112233, e.background);

        ParseResult again = ProjectJson.parse(ProjectJson.toJsonString(r.getProject(), 0));
        assertTrue(again.describeErrors(10), again.isValid());
        Element q = again.getProject().scenes.get(0).elements.get(0);
        assertEquals("serif", q.fontFamily);
        assertTrue(q.italic);
        assertEquals(0.25, q.letterSpacing, 1e-9);
        assertEquals(1.5, q.lineSpacing, 1e-9);
        assertEquals(0xFF112233, q.background);
    }

    @Test
    public void textDefaultsAreUnchanged() {
        ParseResult r = ProjectJson.parse(project(TEXT + "}"));
        assertTrue(r.describeErrors(10), r.isValid());
        Element e = r.getProject().scenes.get(0).elements.get(0);
        assertEquals("sans-serif", e.fontFamily);
        assertFalse(e.italic);
        assertEquals(0, e.letterSpacing, 0);
        assertEquals(1, e.lineSpacing, 0);
        assertFalse(e.hasBackground);
        assertTrue(r.getWarnings().isEmpty());
    }

    @Test
    public void textBackgroundNoneMeansNoBackground() {
        ParseResult r = ProjectJson.parse(project(TEXT + ",\"textBackground\":\"none\"}"));
        assertTrue(r.describeErrors(10), r.isValid());
        assertFalse(r.getProject().scenes.get(0).elements.get(0).hasBackground);
    }

    @Test
    public void unknownFontFallsBackWithWarning() {
        ParseResult r = ProjectJson.parse(project(TEXT + ",\"fontFamily\":\"Comic Papyrus\"}"));
        assertTrue(r.describeErrors(10), r.isValid());
        assertEquals("sans-serif", r.getProject().scenes.get(0).elements.get(0).fontFamily);
        assertEquals(1, r.getWarnings().size());
    }

    @Test
    public void outOfRangeTextSpacingIsAnError() {
        assertFalse(ProjectJson.parse(project(TEXT + ",\"letterSpacing\":9}")).isValid());
        assertFalse(ProjectJson.parse(project(TEXT + ",\"lineHeight\":0.1}")).isValid());
        assertFalse(ProjectJson.parse(project(TEXT + ",\"lineHeight\":6}")).isValid());
    }

    @Test
    public void clipTimingRoundTrips() {
        String json = project("{\"id\":\"c1\",\"type\":\"circle\",\"x\":100,\"y\":100,\"radius\":30,"
                + "\"fill\":\"#FF0000\",\"start\":1.5,\"duration\":2}");
        ParseResult r = ProjectJson.parse(json);
        assertTrue(r.describeErrors(10), r.isValid());
        Element e = r.getProject().scenes.get(0).elements.get(0);
        assertEquals(1.5, e.start, 1e-9);
        assertEquals(2, e.clipDuration, 1e-9);
        assertEquals(3.5, e.clipEnd(5), 1e-9);

        Project again = ProjectJson.parse(ProjectJson.toJsonString(r.getProject(), 0)).getProject();
        Element q = again.scenes.get(0).elements.get(0);
        assertEquals(1.5, q.start, 1e-9);
        assertEquals(2, q.clipDuration, 1e-9);
    }

    @Test
    public void clipWithoutDurationRunsToSceneEnd() {
        ParseResult r = ProjectJson.parse(project("{\"id\":\"c1\",\"type\":\"circle\",\"x\":100,\"y\":100,"
                + "\"radius\":30,\"fill\":\"#FF0000\",\"start\":1}"));
        assertTrue(r.describeErrors(10), r.isValid());
        Element e = r.getProject().scenes.get(0).elements.get(0);
        assertEquals(5, e.clipEnd(5), 1e-9);
        assertTrue(e.isActiveAt(1, 5));
        assertTrue(e.isActiveAt(4.9, 5));
        assertFalse(e.isActiveAt(0.5, 5));
    }

    @Test
    public void clipIsHalfOpenInterval() {
        Element e = new Element();
        e.start = 1;
        e.clipDuration = 2;
        assertFalse(e.isActiveAt(0.99, 5));
        assertTrue(e.isActiveAt(1, 5));
        assertTrue(e.isActiveAt(2.99, 5));
        assertFalse(e.isActiveAt(3, 5));
    }

    @Test
    public void clipRunningToSceneEndIsVisibleOnTheLastInstant() {
        Element e = new Element();
        e.start = 1;
        assertTrue(e.isActiveAt(5, 5));
        e.clipDuration = 4;
        assertTrue(e.isActiveAt(5, 5));
    }

    @Test
    public void negativeClipStartIsAnError() {
        assertFalse(ProjectJson.parse(project("{\"id\":\"c1\",\"type\":\"circle\",\"x\":1,\"y\":1,"
                + "\"radius\":3,\"fill\":\"#FF0000\",\"start\":-1}")).isValid());
    }
}
