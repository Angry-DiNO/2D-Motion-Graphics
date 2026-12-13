package com.angrydino.motiongraphics.ui.editor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.core.content.ContextCompat;

import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.editor.EditorSession;
import com.angrydino.motiongraphics.editor.Keyframes;
import com.angrydino.motiongraphics.engine.Timeline;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.Scene;
import com.google.android.material.color.MaterialColors;

import java.util.List;
import java.util.Locale;

/**
 * Timeline of the current scene: a time ruler, one track per layer (top layer first) with a clip
 * bar and keyframe markers, and the playhead. Drag the ruler to scrub, drag a clip to move it,
 * drag its ends to trim it, tap a track to select it, and pinch to zoom. The track header
 * toggles visibility and lock.
 */
public class TimelineView extends View implements EditorSession.Listener {

    public interface Callbacks {
        void onUserInteraction();
    }

    private enum Drag { NONE, SCRUB, SCROLL, CLIP_MOVE, TRIM_START, TRIM_END }

    public static final float MIN_PX_PER_SECOND = 20f;
    public static final float MAX_PX_PER_SECOND = 600f;

    private final float density;
    private final int touchSlop;
    private final ScaleGestureDetector scaleDetector;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private final float headerW;
    private final float rulerH;
    private final float rowH;
    private final float handleW;
    private final float iconSize;

    private final int cSurface;
    private final int cHeader;
    private final int cRowA;
    private final int cRowB;
    private final int cRowSelected;
    private final int cClip;
    private final int cClipSelected;
    private final int cOnClip;
    private final int cOnClipSelected;
    private final int cText;
    private final int cTextDim;
    private final int cKey;
    private final int cPlayhead;
    private final int cOutline;

    private final Drawable iconVisible;
    private final Drawable iconHidden;
    private final Drawable iconLocked;
    private final Drawable iconUnlocked;

    private EditorSession session;
    private Callbacks callbacks;

    private float pxPerSecond = 80f;
    private float scrollX;
    private float scrollY;

    private Drag drag = Drag.NONE;
    private float downX;
    private float downY;
    private float lastX;
    private float lastY;
    private boolean moved;
    private boolean pinching;
    private Element dragElement;
    private double dragStart;
    private double dragDuration;
    private boolean gestureOpen;

    public TimelineView(Context context) {
        this(context, null);
    }

    public TimelineView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        headerW = 124 * density;
        rulerH = 28 * density;
        rowH = 40 * density;
        handleW = 16 * density;
        iconSize = 18 * density;

        cSurface = color(com.google.android.material.R.attr.colorSurface);
        cHeader = color(com.google.android.material.R.attr.colorSurfaceContainer);
        cRowA = color(com.google.android.material.R.attr.colorSurface);
        cRowB = color(com.google.android.material.R.attr.colorSurfaceContainerLow);
        cRowSelected = color(com.google.android.material.R.attr.colorSecondaryContainer);
        cClip = color(com.google.android.material.R.attr.colorPrimaryContainer);
        cClipSelected = color(androidx.appcompat.R.attr.colorPrimary);
        cOnClip = color(com.google.android.material.R.attr.colorOnPrimaryContainer);
        cOnClipSelected = color(com.google.android.material.R.attr.colorOnPrimary);
        cText = color(com.google.android.material.R.attr.colorOnSurface);
        cTextDim = color(com.google.android.material.R.attr.colorOnSurfaceVariant);
        cKey = color(com.google.android.material.R.attr.colorTertiary);
        cPlayhead = color(com.google.android.material.R.attr.colorError);
        cOutline = color(com.google.android.material.R.attr.colorOutlineVariant);

        iconVisible = tinted(R.drawable.ic_visibility);
        iconHidden = tinted(R.drawable.ic_visibility_off);
        iconLocked = tinted(R.drawable.ic_lock);
        iconUnlocked = tinted(R.drawable.ic_lock_open);

        text.setTextSize(12 * density);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(density);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector d) {
                pinching = true;
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoomAround(d.getFocusX(), pxPerSecond * d.getScaleFactor());
                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector d) {
                pinching = false;
            }
        });
    }

    private int color(int attr) {
        return MaterialColors.getColor(this, attr);
    }

    private Drawable tinted(int res) {
        Drawable d = ContextCompat.getDrawable(getContext(), res);
        return d == null ? null : d.mutate();
    }

    public void bind(EditorSession s, Callbacks c) {
        this.session = s;
        this.callbacks = c;
        s.addListener(this);
    }

    // ------------------------------------------------------------------ zoom and scroll

    public float getPxPerSecond() {
        return pxPerSecond;
    }

    public void zoomBy(float factor) {
        zoomAround(headerW + (getWidth() - headerW) / 2f, pxPerSecond * factor);
    }

    private void zoomAround(float focusX, float newPx) {
        float clamped = Math.max(MIN_PX_PER_SECOND, Math.min(MAX_PX_PER_SECOND, newPx));
        float timeAtFocus = (focusX - headerW + scrollX) / pxPerSecond;
        pxPerSecond = clamped;
        scrollX = timeAtFocus * pxPerSecond - (focusX - headerW);
        clampScroll();
        invalidate();
    }

    private float contentWidth() {
        return (float) (session.currentScene().duration * pxPerSecond) + 24 * density;
    }

    private void clampScroll() {
        if (session == null) {
            return;
        }
        float maxX = Math.max(0, contentWidth() - (getWidth() - headerW));
        scrollX = Math.max(0, Math.min(scrollX, maxX));
        int rows = session.currentScene().elements.size();
        float maxY = Math.max(0, rows * rowH - (getHeight() - rulerH));
        scrollY = Math.max(0, Math.min(scrollY, maxY));
    }

    /** Scrolls horizontally so the playhead stays on screen while playing or stepping. */
    private void ensurePlayheadVisible() {
        float x = playheadX();
        float left = headerW + 8 * density;
        float right = getWidth() - 8 * density;
        if (x < left) {
            scrollX -= left - x;
        } else if (x > right) {
            scrollX += x - right;
        }
        clampScroll();
    }

    private float timeToX(double t) {
        return (float) (headerW + t * pxPerSecond - scrollX);
    }

    private double xToTime(float x) {
        return (x - headerW + scrollX) / pxPerSecond;
    }

    private float playheadX() {
        return timeToX(session.localTime());
    }

    // ------------------------------------------------------------------ session callbacks

    @Override
    public void onDocumentChanged() {
        clampScroll();
        invalidate();
    }

    @Override
    public void onSelectionChanged() {
        invalidate();
    }

    @Override
    public void onPlayheadChanged() {
        if (session != null) {
            ensurePlayheadVisible();
        }
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        clampScroll();
    }

    // ------------------------------------------------------------------ drawing

    private Element rowElement(int row) {
        List<Element> els = session.currentScene().elements;
        return els.get(els.size() - 1 - row);
    }

    private int rowCount() {
        return session.currentScene().elements.size();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(cSurface);
        if (session == null) {
            return;
        }
        Scene scene = session.currentScene();
        int rows = rowCount();
        float w = getWidth();
        float h = getHeight();

        // Tracks and clips (clipped to the area right of the header, below the ruler).
        canvas.save();
        canvas.clipRect(headerW, rulerH, w, h);
        for (int i = 0; i < rows; i++) {
            float top = rulerH + i * rowH - scrollY;
            if (top + rowH < rulerH || top > h) {
                continue;
            }
            Element e = rowElement(i);
            boolean selected = e.id.equals(session.getSelectedId());
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(selected ? cRowSelected : (i % 2 == 0 ? cRowA : cRowB));
            canvas.drawRect(headerW, top, w, top + rowH, fill);
            drawClip(canvas, e, scene, top, selected);
            drawKeys(canvas, e, top, selected);
        }
        // Region after the end of the scene.
        float endX = timeToX(scene.duration);
        fill.setColor(cHeader);
        fill.setAlpha(150);
        if (endX < w) {
            canvas.drawRect(Math.max(endX, headerW), rulerH, w, h, fill);
        }
        fill.setAlpha(255);
        canvas.restore();

        if (rows == 0) {
            text.setColor(cTextDim);
            text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(getContext().getString(R.string.timeline_empty), headerW + 12 * density,
                    rulerH + 28 * density, text);
        }

        drawRuler(canvas, scene);

        // Playhead.
        float px = playheadX();
        if (px >= headerW - 1 && px <= w) {
            line.setColor(cPlayhead);
            line.setStrokeWidth(2 * density);
            canvas.drawLine(px, 0, px, h, line);
            fill.setColor(cPlayhead);
            path.reset();
            path.moveTo(px - 7 * density, 0);
            path.lineTo(px + 7 * density, 0);
            path.lineTo(px, 11 * density);
            path.close();
            canvas.drawPath(path, fill);
            line.setStrokeWidth(density);
        }

        // Header column last so it overlays scrolled content.
        canvas.save();
        canvas.clipRect(0, rulerH, headerW, h);
        for (int i = 0; i < rows; i++) {
            float top = rulerH + i * rowH - scrollY;
            if (top + rowH < rulerH || top > h) {
                continue;
            }
            drawHeader(canvas, rowElement(i), top);
        }
        canvas.restore();
        fill.setColor(cHeader);
        canvas.drawRect(0, 0, headerW, rulerH, fill);
        line.setColor(cOutline);
        canvas.drawLine(headerW, 0, headerW, h, line);
    }

    private void drawHeader(Canvas canvas, Element e, float top) {
        boolean selected = e.id.equals(session.getSelectedId());
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(selected ? cRowSelected : cHeader);
        canvas.drawRect(0, top, headerW, top + rowH, fill);
        line.setColor(cOutline);
        canvas.drawLine(0, top + rowH, headerW, top + rowH, line);

        float iconY = top + (rowH - iconSize) / 2f;
        float lockX = headerW - iconSize - 6 * density;
        float eyeX = lockX - iconSize - 4 * density;
        drawIcon(canvas, e.visible ? iconVisible : iconHidden, eyeX, iconY, e.visible ? cText : cTextDim);
        drawIcon(canvas, e.locked ? iconLocked : iconUnlocked, lockX, iconY, e.locked ? cText : cTextDim);

        text.setColor(e.visible ? cText : cTextDim);
        text.setTextAlign(Paint.Align.LEFT);
        String name = e.name != null ? e.name : e.id;
        float maxW = eyeX - 14 * density;
        canvas.drawText(ellipsize(name, maxW), 8 * density, top + rowH / 2f + 4 * density, text);
    }

    private void drawIcon(Canvas canvas, Drawable d, float x, float y, int tint) {
        if (d == null) {
            return;
        }
        d.setBounds(Math.round(x), Math.round(y), Math.round(x + iconSize), Math.round(y + iconSize));
        d.setTint(tint);
        d.draw(canvas);
    }

    private String ellipsize(String s, float maxWidth) {
        if (text.measureText(s) <= maxWidth) {
            return s;
        }
        int n = s.length();
        while (n > 1 && text.measureText(s, 0, n) + text.measureText("…") > maxWidth) {
            n--;
        }
        return s.substring(0, n) + "…";
    }

    private void drawClip(Canvas canvas, Element e, Scene scene, float top, boolean selected) {
        float x0 = timeToX(e.start);
        float x1 = timeToX(e.clipEnd(scene.duration));
        float pad = 5 * density;
        rect.set(x0, top + pad, Math.max(x1, x0 + 6 * density), top + rowH - pad);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(selected ? cClipSelected : cClip);
        fill.setAlpha(e.visible ? 255 : 90);
        canvas.drawRoundRect(rect, 8 * density, 8 * density, fill);
        fill.setAlpha(255);
        if (e.locked) {
            line.setColor(cOutline);
            line.setStrokeWidth(2 * density);
            canvas.drawRoundRect(rect, 8 * density, 8 * density, line);
            line.setStrokeWidth(density);
        }
        if (selected && !e.locked) {
            // Trim grips.
            fill.setColor(cOnClipSelected);
            float gy = rect.centerY();
            canvas.drawRoundRect(rect.left + 4 * density, gy - 7 * density, rect.left + 7 * density,
                    gy + 7 * density, 2 * density, 2 * density, fill);
            canvas.drawRoundRect(rect.right - 7 * density, gy - 7 * density, rect.right - 4 * density,
                    gy + 7 * density, 2 * density, 2 * density, fill);
        }
        text.setColor(selected ? cOnClipSelected : cOnClip);
        text.setTextAlign(Paint.Align.LEFT);
        float textLeft = Math.max(rect.left, headerW) + 12 * density;
        float avail = rect.right - textLeft - 10 * density;
        if (avail > 24 * density) {
            canvas.drawText(ellipsize(e.name != null ? e.name : e.id, avail), textLeft,
                    rect.centerY() + 4 * density, text);
        }
    }

    private void drawKeys(Canvas canvas, Element e, float top, boolean selected) {
        List<Double> times = Keyframes.allKeyTimes(e);
        if (times.isEmpty()) {
            return;
        }
        float cy = top + rowH - 8 * density;
        float r = 5 * density;
        fill.setStyle(Paint.Style.FILL);
        for (Double t : times) {
            float cx = timeToX(t);
            if (cx < headerW - r || cx > getWidth() + r) {
                continue;
            }
            fill.setColor(cKey);
            path.reset();
            path.moveTo(cx, cy - r);
            path.lineTo(cx + r, cy);
            path.lineTo(cx, cy + r);
            path.lineTo(cx - r, cy);
            path.close();
            canvas.drawPath(path, fill);
        }
    }

    private void drawRuler(Canvas canvas, Scene scene) {
        float w = getWidth();
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(cHeader);
        canvas.drawRect(headerW, 0, w, rulerH, fill);
        double[] steps = {0.1, 0.25, 0.5, 1, 2, 5, 10, 30, 60};
        double step = steps[steps.length - 1];
        for (double s : steps) {
            if (s * pxPerSecond >= 56 * density) {
                step = s;
                break;
            }
        }
        canvas.save();
        canvas.clipRect(headerW, 0, w, rulerH);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(cTextDim);
        line.setColor(cOutline);
        double first = Math.floor(xToTime(headerW) / step) * step;
        for (double t = Math.max(0, first); t <= scene.duration + 1e-6 && timeToX(t) < w; t += step) {
            float x = timeToX(t);
            canvas.drawLine(x, rulerH - 8 * density, x, rulerH, line);
            canvas.drawText(label(t, step), x + 3 * density, rulerH - 12 * density, text);
        }
        canvas.restore();
        line.setColor(cOutline);
        canvas.drawLine(headerW, rulerH, w, rulerH, line);
    }

    private static String label(double t, double step) {
        if (step >= 1) {
            return (int) Math.round(t) + "s";
        }
        return String.format(Locale.US, "%.1fs", t);
    }

    // ------------------------------------------------------------------ touch

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (session == null) {
            return false;
        }
        scaleDetector.onTouchEvent(ev);
        if (pinching || ev.getPointerCount() > 1) {
            cancelDrag();
            return true;
        }
        float x = ev.getX();
        float y = ev.getY();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (callbacks != null) {
                    callbacks.onUserInteraction();
                }
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                downX = x;
                downY = y;
                lastX = x;
                lastY = y;
                moved = false;
                beginTouch(x, y);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!moved && Math.hypot(x - downX, y - downY) > touchSlop) {
                    moved = true;
                }
                if (moved) {
                    dragTo(x, y);
                }
                lastX = x;
                lastY = y;
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved) {
                    tap(x, y);
                }
                finishDrag();
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                finishDrag();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void cancelDrag() {
        finishDrag();
        drag = Drag.NONE;
    }

    private void finishDrag() {
        if (gestureOpen) {
            session.endGesture();
            gestureOpen = false;
        }
        drag = Drag.NONE;
        dragElement = null;
    }

    private void beginTouch(float x, float y) {
        drag = Drag.SCROLL;
        dragElement = null;
        if (y < rulerH && x >= headerW) {
            drag = Drag.SCRUB;
            scrubTo(x);
            return;
        }
        if (x < headerW) {
            return;
        }
        int row = rowAt(y);
        if (row < 0) {
            return;
        }
        Element e = rowElement(row);
        Scene scene = session.currentScene();
        float x0 = timeToX(e.start);
        float x1 = timeToX(e.clipEnd(scene.duration));
        boolean selected = e.id.equals(session.getSelectedId());
        if (x >= x0 - 4 * density && x <= Math.max(x1, x0 + 6 * density) + 4 * density) {
            dragElement = e;
            dragStart = e.start;
            dragDuration = e.clipDuration;
            if (!e.locked && selected && Math.abs(x - x0) <= handleW) {
                drag = Drag.TRIM_START;
            } else if (!e.locked && selected && Math.abs(x - x1) <= handleW) {
                drag = Drag.TRIM_END;
            } else if (!e.locked) {
                drag = Drag.CLIP_MOVE;
            }
        }
    }

    private int rowAt(float y) {
        if (y < rulerH) {
            return -1;
        }
        int row = (int) Math.floor((y - rulerH + scrollY) / rowH);
        return row >= 0 && row < rowCount() ? row : -1;
    }

    private void dragTo(float x, float y) {
        switch (drag) {
            case SCRUB:
                scrubTo(x);
                break;
            case SCROLL:
                scrollX -= x - lastX;
                scrollY -= y - lastY;
                clampScroll();
                invalidate();
                break;
            case CLIP_MOVE:
            case TRIM_START:
            case TRIM_END:
                dragClip(x);
                break;
            default:
                break;
        }
    }

    private void scrubTo(float x) {
        double local = Math.max(0, Math.min(xToTime(x), session.currentScene().duration));
        double fps = session.getProject().settings.fps;
        local = Math.round(local * fps) / fps;
        session.setPlayhead(Timeline.sceneStart(session.getProject(), session.getSceneIndex()) + local);
    }

    private void dragClip(float x) {
        if (dragElement == null) {
            return;
        }
        session.select(dragElement.id);
        double fps = session.getProject().settings.fps;
        double dt = (x - downX) / pxPerSecond;
        double sceneLen = session.currentScene().duration;
        double origEnd = dragDuration < 0 ? sceneLen : Math.min(sceneLen, dragStart + dragDuration);
        double start = dragStart;
        double end = origEnd;
        switch (drag) {
            case CLIP_MOVE: {
                double len = origEnd - dragStart;
                start = Math.max(0, Math.min(snap(dragStart + dt, fps), sceneLen - len));
                end = start + len;
                break;
            }
            case TRIM_START:
                start = Math.max(0, Math.min(snap(dragStart + dt, fps), origEnd - 0.05));
                break;
            case TRIM_END:
                end = Math.max(dragStart + 0.05, Math.min(snap(origEnd + dt, fps), sceneLen));
                break;
            default:
                break;
        }
        if (!gestureOpen) {
            session.beginGesture();
            gestureOpen = true;
        }
        session.setClip(dragElement.id, start, Double.valueOf(end - start));
        invalidate();
    }

    /** Snaps to the frame grid and, when close, to the playhead. */
    private double snap(double t, double fps) {
        double frame = Math.round(t * fps) / fps;
        double head = session.localTime();
        if (Math.abs(frame - head) * pxPerSecond <= 6 * density) {
            return head;
        }
        return frame;
    }

    private void tap(float x, float y) {
        if (y < rulerH) {
            return;
        }
        int row = rowAt(y);
        if (row < 0) {
            if (x >= headerW) {
                // Empty space: just move the playhead there.
                scrubTo(x);
            }
            return;
        }
        Element e = rowElement(row);
        if (x < headerW) {
            float lockX = headerW - iconSize - 6 * density;
            float eyeX = lockX - iconSize - 4 * density;
            float slop = 6 * density;
            if (x >= lockX - slop) {
                session.setLocked(e.id, !e.locked);
            } else if (x >= eyeX - slop) {
                session.setVisible(e.id, !e.visible);
            } else {
                session.select(e.id);
            }
            return;
        }
        // Keyframe markers seek to their time.
        float cy = rulerH + row * rowH - scrollY + rowH - 8 * density;
        if (Math.abs(y - cy) <= 12 * density) {
            for (Double t : Keyframes.allKeyTimes(e)) {
                if (Math.abs(timeToX(t) - x) <= 12 * density) {
                    session.select(e.id);
                    session.setPlayhead(Timeline.sceneStart(session.getProject(), session.getSceneIndex()) + t);
                    return;
                }
            }
        }
        float x0 = timeToX(e.start);
        float x1 = timeToX(e.clipEnd(session.currentScene().duration));
        if (x >= x0 && x <= x1) {
            session.select(e.id);
        } else {
            session.select(e.id);
            scrubTo(x);
        }
    }
}
