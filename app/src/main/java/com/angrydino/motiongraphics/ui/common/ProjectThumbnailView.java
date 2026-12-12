package com.angrydino.motiongraphics.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;

import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.render.FrameRenderer;

/** Draws a still frame of a project (shown at about one second in, so titles are visible). */
public class ProjectThumbnailView extends View {

    private final FrameRenderer renderer = new FrameRenderer();
    private Project project;

    public ProjectThumbnailView(Context context) {
        super(context);
    }

    public ProjectThumbnailView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setProject(Project p) {
        this.project = p;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (project == null || project.scenes.isEmpty()) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        // Fit the project's aspect ratio inside the view, centered.
        float pa = project.settings.width / (float) project.settings.height;
        float va = w / (float) h;
        int dw = w;
        int dh = h;
        if (pa > va) {
            dh = Math.round(w / pa);
        } else {
            dw = Math.round(h * pa);
        }
        canvas.save();
        canvas.translate((w - dw) / 2f, (h - dh) / 2f);
        canvas.clipRect(0, 0, dw, dh);
        double t = Math.min(1.0, project.scenes.get(0).duration);
        renderer.render(project, t, canvas, dw, dh);
        canvas.restore();
    }
}
