package com.angrydino.motiongraphics.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ModelTest {

    @Test
    public void parsesColorForms() {
        assertEquals(0xFFAABBCC, Colors.parse("#ABC"));
        assertEquals(0xFF112233, Colors.parse("#112233"));
        assertEquals(0x80112233, Colors.parse("#80112233"));
        assertFalse(Colors.isValid("112233"));
        assertFalse(Colors.isValid("#12345"));
        assertFalse(Colors.isValid("#GGGGGG"));
        assertFalse(Colors.isValid(null));
    }

    @Test
    public void formatsColors() {
        assertEquals("#FFD700", Colors.toHex(0xFFFFD700));
        assertEquals("#80112233", Colors.toHex(0x80112233));
    }

    @Test
    public void formatSettings() {
        ProjectSettings a = ProjectSettings.forFormat("16:9", 1080, 30);
        assertEquals(1920, a.width);
        assertEquals(1080, a.height);
        ProjectSettings b = ProjectSettings.forFormat("9:16", 720, 60);
        assertEquals(720, b.width);
        assertEquals(1280, b.height);
        assertEquals("9:16", b.aspectLabel());
        ProjectSettings c = ProjectSettings.forFormat("1:1", 1080, 24);
        assertEquals(c.width, c.height);
        assertEquals("1:1", c.aspectLabel());
        assertTrue(ProjectSettings.isSupportedFps(24));
        assertFalse(ProjectSettings.isSupportedFps(25));
    }

    @Test
    public void projectDurationAndFrames() {
        Project p = new Project();
        p.settings = new ProjectSettings(100, 100, 30);
        Scene s = new Scene();
        s.duration = 2.5;
        p.scenes.add(s);
        assertEquals(2.5, p.durationSeconds(), 0);
        assertEquals(75, p.totalFrames());
    }

    @Test
    public void copyIsDeep() {
        Project p = new Project();
        Scene s = new Scene();
        Element e = new Element();
        e.type = ElementType.CIRCLE;
        e.x = 5;
        s.elements.add(e);
        p.scenes.add(s);
        Project q = p.copy();
        q.scenes.get(0).elements.get(0).x = 99;
        assertEquals(5, e.x, 0);
    }
}
