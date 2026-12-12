package com.angrydino.motiongraphics.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Root of the versioned project document. */
public final class Project {

    /** Current schema version written by this app. */
    public static final int SCHEMA_VERSION = 1;

    public String id;
    public String name;
    public long createdAt;
    public long modifiedAt;
    public ProjectSettings settings = new ProjectSettings();
    public final List<Scene> scenes = new ArrayList<Scene>();

    public static String newId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    /** Sum of scene durations in seconds. */
    public double durationSeconds() {
        double total = 0;
        for (Scene s : scenes) {
            total += s.duration;
        }
        return total;
    }

    public int totalFrames() {
        return (int) Math.round(durationSeconds() * settings.fps);
    }

    public int elementCount() {
        int n = 0;
        for (Scene s : scenes) {
            n += s.elements.size();
        }
        return n;
    }

    /** Deep copy; keeps the id unless a new one is assigned by the caller. */
    public Project copy() {
        Project p = new Project();
        p.id = id;
        p.name = name;
        p.createdAt = createdAt;
        p.modifiedAt = modifiedAt;
        p.settings = settings.copy();
        for (Scene s : scenes) {
            p.scenes.add(s.copy());
        }
        return p;
    }
}
