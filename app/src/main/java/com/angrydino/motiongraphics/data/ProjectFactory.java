package com.angrydino.motiongraphics.data;

import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.ProjectSettings;
import com.angrydino.motiongraphics.model.PropertyAnimation;
import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Easing;
import com.angrydino.motiongraphics.model.Scene;

/** Builds new projects. A new project starts with one scene and a short animated title. */
public final class ProjectFactory {

    private ProjectFactory() {
    }

    public static Project create(String name, ProjectSettings settings, int seconds) {
        Project p = new Project();
        p.name = name;
        p.settings = settings;
        Scene s = new Scene();
        s.id = "scene_1";
        s.name = "Scene 1";
        s.duration = seconds;
        s.background = 0xFF101820;
        p.scenes.add(s);

        Element title = new Element();
        title.id = "title_1";
        title.type = ElementType.TEXT;
        title.name = "Title";
        title.text = name;
        title.x = settings.width / 2.0;
        title.y = settings.height / 2.0;
        title.width = settings.width * 0.8;
        title.fontSize = Math.min(settings.width, settings.height) * 0.09;
        title.bold = true;
        title.fill = 0xFFFFFFFF;
        title.opacity = 1;
        title.animations.add(anim(AnimatableProperty.OPACITY, 0, 1, 0, Math.min(1, seconds), Easing.EASE_OUT));
        title.animations.add(anim(AnimatableProperty.SCALE, 0.8, 1, 0, Math.min(1, seconds), Easing.EASE_OUT));
        s.elements.add(title);
        return p;
    }

    private static PropertyAnimation anim(String property, double from, double to, double start,
                                          double duration, Easing easing) {
        PropertyAnimation a = new PropertyAnimation();
        a.property = property;
        a.from = from;
        a.to = to;
        a.start = start;
        a.duration = duration;
        a.easing = easing;
        return a;
    }
}
