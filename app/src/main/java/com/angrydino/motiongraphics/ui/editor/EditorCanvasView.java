package com.angrydino.motiongraphics.ui.editor;

import android.content.ClipDescription;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.DragEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;

import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.editor.EditorSession;
import com.angrydino.motiongraphics.editor.ElementGeometry;
import com.angrydino.motiongraphics.editor.SnapEngine;
import com.angrydino.motiongraphics.engine.ElementState;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.Scene;
import com.angrydino.motiongraphics.render.FrameRenderer;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

/**
 * The editing canvas: draws the current frame, the selection box with resize and rotate handles,
 * and snap guides. One finger selects, moves, resizes and rotates; two fingers zoom and pan; one
 * finger on empty space pans. Shapes dragged from the palette are dropped here.
 */
public class EditorCanvasView extends View implements EditorSession.Listener {

    public interface Callbacks {
        /** The user started touching the canvas; playback should stop. */
        void onUserInteraction();

        /** A palette item was dropped at project coordinates. */
        void onDropShape(ElementType type, double x, double y);
    }

    public static final String DRAG_LABEL = "motion_shape";

    private enum Mode { NONE, MOVE, RESIZE, ROTATE, PAN }

    private final FrameRenderer renderer = new FrameRenderer();
    private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private final float density;
    private final int touchSlop;
    private final ScaleGestureDetector scaleDetector;

    private EditorSession session;
    private Callbacks callbacks;

    private float zoom = 1f;
    private float offX;
    private float offY;
    private boolean userAdjustedView;

    private int backdrop;
    private int accent;
    private int accentLocked;
    private int guideColor;

    // Gesture state
    private Mode mode = Mode.NONE;
    private float downX;
    private float downY;
    private float lastX;
    private float lastY;
    private boolean moved;
    private double grabDx;
    private double grabDy;
    private boolean gestureOpen;
    private ElementGeometry.Handle activeHandle = ElementGeometry.Handle.NONE;
    private final List<double[]> guides = new ArrayList<double[]>();
    private float lastMidX;
    private float lastMidY;
    private int lastPointerCount;

    public EditorCanvasView(Context context) {
        this(context, null);
    }

    public EditorCanvasView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        backdrop = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainer);
        accent = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary);
        accentLocked = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline);
        guideColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary);
        int onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface);
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(density);
        framePaint.setColor(MaterialColors.compositeARGBWithAlpha(onSurface, 60));
        selectPaint.setStyle(Paint.Style.STROKE);
        selectPaint.setStrokeWidth(2 * density);
        selectPaint.setStrokeJoin(Paint.Join.ROUND);
        handleFill.setStyle(Paint.Style.FILL);
        handleFill.setColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface));
        handleStroke.setStyle(Paint.Style.STROKE);
        handleStroke.setStrokeWidth(2 * density);
        guidePaint.setStyle(Paint.Style.STROKE);
        guidePaint.setStrokeWidth(density);
        guidePaint.setColor(guideColor);
        guidePaint.setPathEffect(new DashPathEffect(new float[]{8 * density, 6 * density}, 0));
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float factor = d.getScaleFactor();
                float newZoom = Math.max(minZoom(), Math.min(maxZoom(), zoom * factor));
                float f = newZoom / zoom;
                offX = d.getFocusX() - (d.getFocusX() - offX) * f;
                offY = d.getFocusY() - (d.getFocusY() - offY) * f;
                zoom = newZoom;
                userAdjustedView = true;
                invalidate();
                return true;
            }
        });
        setContentDescription(context.getString(R.string.editor_tab_properties));
    }

    public void bind(EditorSession s, Callbacks c) {
        this.session = s;
        this.callbacks = c;
        s.addListener(this);
        fit();
    }

    // ------------------------------------------------------------------ view transform

    private float minZoom() {
        return fitZoom() * 0.25f;
    }

    private float maxZoom() {
        return fitZoom() * 12f;
    }

    private float fitZoom() {
        if (session == null || getWidth() == 0 || getHeight() == 0) {
            return 1f;
        }
        Project p = session.getProject();
        float pad = 16 * density;
        float zx = (getWidth() - 2 * pad) / p.settings.width;
        float zy = (getHeight() - 2 * pad) / p.settings.height;
        return Math.max(0.01f, Math.min(zx, zy));
    }

    /** Fits the whole frame in the view and centers it. */
    public void fit() {
        if (session == null || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        Project p = session.getProject();
        zoom = fitZoom();
        offX = (getWidth() - p.settings.width * zoom) / 2f;
        offY = (getHeight() - p.settings.height * zoom) / 2f;
        userAdjustedView = false;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!userAdjustedView) {
            fit();
        }
    }

    private double toProjectX(float sx) {
        return (sx - offX) / zoom;
    }

    private double toProjectY(float sy) {
        return (sy - offY) / zoom;
    }

    private float toScreenX(double px) {
        return (float) (offX + px * zoom);
    }

    private float toScreenY(double py) {
        return (float) (offY + py * zoom);
    }

    // ------------------------------------------------------------------ session callbacks

    @Override
    public void onDocumentChanged() {
        invalidate();
    }

    @Override
    public void onSelectionChanged() {
        invalidate();
    }

    @Override
    public void onPlayheadChanged() {
        invalidate();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(backdrop);
        if (session == null) {
            return;
        }
        Project p = session.getProject();
        int pw = p.settings.width;
        int ph = p.settings.height;
        canvas.save();
        canvas.translate(offX, offY);
        canvas.scale(zoom, zoom);
        canvas.clipRect(0, 0, pw, ph);
        renderer.render(p, session.getPlayhead(), canvas, pw, ph);
        canvas.restore();
        canvas.drawRect(offX, offY, offX + pw * zoom, offY + ph * zoom, framePaint);

        for (double[] g : guides) {
            canvas.drawLine(toScreenX(g[0]), toScreenY(g[1]), toScreenX(g[2]), toScreenY(g[3]), guidePaint);
        }
        drawSelection(canvas);
    }

    private void drawSelection(Canvas canvas) {
        Element e = session.selected();
        if (e == null || !e.visible || !e.isActiveAt(session.localTime(), session.currentScene().duration)) {
            return;
        }
        ElementGeometry.Box box = ElementGeometry.boxOf(e, session.stateOf(e));
        double[] c = ElementGeometry.corners(box);
        path.reset();
        path.moveTo(toScreenX(c[0]), toScreenY(c[1]));
        for (int i = 2; i < 8; i += 2) {
            path.lineTo(toScreenX(c[i]), toScreenY(c[i + 1]));
        }
        path.close();
        selectPaint.setColor(e.locked ? accentLocked : accent);
        canvas.drawPath(path, selectPaint);
        if (e.locked) {
            return;
        }
        handleStroke.setColor(accent);
        float r = 7 * density;
        for (int i = 0; i < 8; i += 2) {
            float x = toScreenX(c[i]);
            float y = toScreenY(c[i + 1]);
            canvas.drawRect(x - r, y - r, x + r, y + r, handleFill);
            canvas.drawRect(x - r, y - r, x + r, y + r, handleStroke);
        }
        // Rotate handle on a stem above the top edge.
        double offset = rotateOffsetProject();
        double[] top = ElementGeometry.toWorld(box, 0, -box.hh);
        double[] knob = ElementGeometry.toWorld(box, 0, -box.hh - offset);
        canvas.drawLine(toScreenX(top[0]), toScreenY(top[1]), toScreenX(knob[0]), toScreenY(knob[1]), selectPaint);
        canvas.drawCircle(toScreenX(knob[0]), toScreenY(knob[1]), 9 * density, handleFill);
        canvas.drawCircle(toScreenX(knob[0]), toScreenY(knob[1]), 9 * density, handleStroke);
    }

    private double rotateOffsetProject() {
        return 36 * density / zoom;
    }

    private double handleRadiusProject() {
        return 22 * density / zoom;
    }

    // ------------------------------------------------------------------ touch

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (session == null) {
            return false;
        }
        scaleDetector.onTouchEvent(ev);
        int count = ev.getPointerCount();
        if (count >= 2) {
            abortSingleGesture();
            panWithTwoFingers(ev);
            lastPointerCount = count;
            return true;
        }
        if (lastPointerCount >= 2) {
            // One finger remains after a pinch: ignore it until a fresh touch begins.
            int a = ev.getActionMasked();
            lastPointerCount = (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) ? 0 : 1;
            lastX = ev.getX();
            lastY = ev.getY();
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
                    dragTouch(x, y);
                }
                lastX = x;
                lastY = y;
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved && mode == Mode.PAN) {
                    session.select(null);
                }
                endTouch();
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                endTouch();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void panWithTwoFingers(MotionEvent ev) {
        float mx = (ev.getX(0) + ev.getX(1)) / 2f;
        float my = (ev.getY(0) + ev.getY(1)) / 2f;
        if (lastPointerCount < 2) {
            lastMidX = mx;
            lastMidY = my;
        } else if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
            offX += mx - lastMidX;
            offY += my - lastMidY;
            userAdjustedView = true;
            invalidate();
        }
        lastMidX = mx;
        lastMidY = my;
    }

    private void abortSingleGesture() {
        if (gestureOpen) {
            session.endGesture();
            gestureOpen = false;
        }
        guides.clear();
        mode = Mode.NONE;
    }

    private void beginTouch(float sx, float sy) {
        double px = toProjectX(sx);
        double py = toProjectY(sy);
        mode = Mode.PAN;
        activeHandle = ElementGeometry.Handle.NONE;

        Element sel = session.selected();
        if (sel != null && !sel.locked && sel.visible
                && sel.isActiveAt(session.localTime(), session.currentScene().duration)) {
            ElementGeometry.Box box = ElementGeometry.boxOf(sel, session.stateOf(sel));
            ElementGeometry.Handle h = ElementGeometry.hitHandle(box, px, py, handleRadiusProject(),
                    rotateOffsetProject());
            if (h == ElementGeometry.Handle.ROTATE) {
                mode = Mode.ROTATE;
                return;
            }
            if (h != ElementGeometry.Handle.NONE) {
                mode = Mode.RESIZE;
                activeHandle = h;
                return;
            }
        }
        Element hit = topmostAt(px, py);
        if (hit != null) {
            session.select(hit.id);
            ElementState s = session.stateOf(hit);
            grabDx = px - s.x;
            grabDy = py - s.y;
            mode = Mode.MOVE;
        }
    }

    private Element topmostAt(double px, double py) {
        Scene scene = session.currentScene();
        double local = session.localTime();
        double pad = 6 * density / zoom;
        for (int i = scene.elements.size() - 1; i >= 0; i--) {
            Element e = scene.elements.get(i);
            if (!e.visible || e.locked || !e.isActiveAt(local, scene.duration)) {
                continue;
            }
            ElementState s = session.stateOf(e);
            if (s.opacity <= 0) {
                continue;
            }
            if (ElementGeometry.contains(ElementGeometry.boxOf(e, s), px, py, pad)) {
                return e;
            }
        }
        return null;
    }

    private void dragTouch(float sx, float sy) {
        double px = toProjectX(sx);
        double py = toProjectY(sy);
        switch (mode) {
            case PAN:
                offX += sx - lastX;
                offY += sy - lastY;
                userAdjustedView = true;
                invalidate();
                break;
            case MOVE:
                openGesture();
                moveSelected(px - grabDx, py - grabDy);
                break;
            case ROTATE: {
                Element e = session.selected();
                if (e != null) {
                    openGesture();
                    ElementGeometry.Box box = ElementGeometry.boxOf(e, session.stateOf(e));
                    session.rotateSelectedTo(ElementGeometry.rotationFor(box, px, py, true));
                }
                break;
            }
            case RESIZE: {
                Element e = session.selected();
                if (e != null) {
                    openGesture();
                    ElementState s = session.stateOf(e);
                    ElementGeometry.Box box = ElementGeometry.boxOf(e, s);
                    double[] halves = ElementGeometry.resizedHalves(box, s.scale, px, py,
                            ElementGeometry.keepsAspect(e.type));
                    session.resizeSelected(halves[0], halves[1]);
                }
                break;
            }
            default:
                break;
        }
    }

    private void openGesture() {
        if (!gestureOpen) {
            session.beginGesture();
            gestureOpen = true;
        }
    }

    private void moveSelected(double cx, double cy) {
        Element e = session.selected();
        if (e == null) {
            return;
        }
        ElementState s = session.stateOf(e);
        ElementGeometry.Box box = ElementGeometry.boxOf(e, s);
        box.cx = cx;
        box.cy = cy;
        double[] bounds = ElementGeometry.aabb(box);
        List<double[]> others = new ArrayList<double[]>();
        Scene scene = session.currentScene();
        double local = session.localTime();
        for (Element o : scene.elements) {
            if (o == e || !o.visible || !o.isActiveAt(local, scene.duration)) {
                continue;
            }
            others.add(ElementGeometry.aabb(ElementGeometry.boxOf(o, session.stateOf(o))));
        }
        Project p = session.getProject();
        SnapEngine.Result snap = SnapEngine.snap(bounds, p.settings.width, p.settings.height, others,
                8 * density / zoom);
        guides.clear();
        guides.addAll(snap.guides);
        session.moveSelectedTo(cx + snap.dx, cy + snap.dy);
    }

    private void endTouch() {
        abortSingleGesture();
        invalidate();
    }

    // ------------------------------------------------------------------ drag and drop from the palette

    @Override
    public boolean onDragEvent(DragEvent event) {
        if (session == null) {
            return false;
        }
        switch (event.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                return event.getClipDescription() != null
                        && event.getClipDescription().hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)
                        && DRAG_LABEL.contentEquals(event.getClipDescription().getLabel());
            case DragEvent.ACTION_DROP: {
                if (event.getClipData() == null || event.getClipData().getItemCount() == 0) {
                    return false;
                }
                CharSequence name = event.getClipData().getItemAt(0).getText();
                ElementType type = ElementType.fromJson(name == null ? null : name.toString());
                if (type == null || callbacks == null) {
                    return false;
                }
                double px = toProjectX(event.getX());
                double py = toProjectY(event.getY());
                Project p = session.getProject();
                px = Math.max(0, Math.min(p.settings.width, px));
                py = Math.max(0, Math.min(p.settings.height, py));
                callbacks.onDropShape(type, px, py);
                return true;
            }
            default:
                return true;
        }
    }
}
