package com.angrydino.motiongraphics.data;

import com.angrydino.motiongraphics.model.Project;

/** Lightweight listing entry for the dashboard; avoids keeping whole projects in memory. */
public final class ProjectSummary {
    public final String id;
    public final String name;
    public final double durationSeconds;
    public final int sceneCount;
    public final int width;
    public final int height;
    public final long modifiedAt;
    /** Full parsed project, used to draw the thumbnail. */
    public final Project project;

    public ProjectSummary(String id, String name, double durationSeconds, int sceneCount,
                          int width, int height, long modifiedAt, Project project) {
        this.id = id;
        this.name = name;
        this.durationSeconds = durationSeconds;
        this.sceneCount = sceneCount;
        this.width = width;
        this.height = height;
        this.modifiedAt = modifiedAt;
        this.project = project;
    }
}
