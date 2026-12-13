package com.angrydino.motiongraphics.render;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.Log;

import com.angrydino.motiongraphics.engine.AnimationEvaluator;
import com.angrydino.motiongraphics.engine.ElementState;
import com.angrydino.motiongraphics.engine.Timeline;
import com.angrydino.motiongraphics.model.Colors;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.Scene;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws one frame of a project onto a Canvas. It has no dependency on any View, so the same
 * code serves the preview player, thumbnails and (in Phase 4) the offline MP4 renderer.
 * Not thread safe: use one instance per thread.
 */
public final class FrameRenderer {

    private static final String TAG = "FrameRenderer";

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, Typeface> typefaces = new HashMap<String, Typeface>();
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final ElementState state = new ElementState();
    private final Timeline.Position position = new Timeline.Position();
    private final Map<String, Path> pathCache = new HashMap<String, Path>();
    private final Map<String, Boolean> badPaths = new HashMap<String, Boolean>();

    public FrameRenderer() {
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        textStrokePaint.setStyle(Paint.Style.STROKE);
        textStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        backgroundPaint.setStyle(Paint.Style.FILL);
    }

    /** Draws the project at global time t, scaled to fit canvasWidth x canvasHeight. */
    public void render(Project project, double t, Canvas canvas, int canvasWidth, int canvasHeight) {
        Timeline.locate(project, t, position);
        if (project.scenes.isEmpty()) {
            canvas.drawColor(0xFF000000);
            return;
        }
        Scene scene = project.scenes.get(position.sceneIndex);
        canvas.save();
        float sx = canvasWidth / (float) project.settings.width;
        float sy = canvasHeight / (float) project.settings.height;
        canvas.scale(sx, sy);
        canvas.drawColor(scene.background);
        for (int i = 0; i < scene.elements.size(); i++) {
            Element e = scene.elements.get(i);
            if (!e.visible || !e.isActiveAt(position.localTime, scene.duration)) {
                continue;
            }
            AnimationEvaluator.evaluate(e, position.localTime, state);
            if (state.opacity <= 0) {
                continue;
            }
            drawElement(canvas, e, state);
        }
        canvas.restore();
    }

    /** Index of the scene used by the most recent {@link #render} call. */
    public int lastSceneIndex() {
        return position.sceneIndex;
    }

    private void drawElement(Canvas canvas, Element e, ElementState s) {
        canvas.save();
        canvas.translate((float) s.x, (float) s.y);
        if (s.rotation != 0) {
            canvas.rotate((float) s.rotation);
        }
        if (s.scale != 1) {
            canvas.scale((float) s.scale, (float) s.scale);
        }
        int fill = Colors.withAlphaFactor(s.fill, s.opacity);
        int stroke = Colors.withAlphaFactor(s.stroke, s.opacity);
        boolean doFill = e.hasFill;
        boolean doStroke = e.hasStroke && s.strokeWidth > 0;
        fillPaint.setColor(fill);
        strokePaint.setColor(stroke);
        strokePaint.setStrokeWidth((float) s.strokeWidth);

        float hw = (float) (s.width / 2);
        float hh = (float) (s.height / 2);
        switch (e.type) {
            case CIRCLE: {
                float r = (float) s.radius;
                if (doFill) {
                    canvas.drawCircle(0, 0, r, fillPaint);
                }
                if (doStroke) {
                    canvas.drawCircle(0, 0, r, strokePaint);
                }
                break;
            }
            case ELLIPSE:
                rect.set(-hw, -hh, hw, hh);
                if (doFill) {
                    canvas.drawOval(rect, fillPaint);
                }
                if (doStroke) {
                    canvas.drawOval(rect, strokePaint);
                }
                break;
            case RECTANGLE:
            case SQUARE:
            case ROUNDED_RECTANGLE: {
                rect.set(-hw, -hh, hw, hh);
                float cr = e.type == ElementType.ROUNDED_RECTANGLE ? (float) e.cornerRadius : 0;
                cr = Math.min(cr, Math.min(hw, hh));
                if (doFill) {
                    canvas.drawRoundRect(rect, cr, cr, fillPaint);
                }
                if (doStroke) {
                    canvas.drawRoundRect(rect, cr, cr, strokePaint);
                }
                break;
            }
            case LINE:
                if (doStroke) {
                    canvas.drawLine(-hw, 0, hw, 0, strokePaint);
                }
                break;
            case POLYGON:
                buildPolygon(path, e.sides, hw, hh);
                drawPath(canvas, doFill, doStroke);
                break;
            case STAR:
                buildStar(path, e.sides, hw, hh, (float) e.innerRatio);
                drawPath(canvas, doFill, doStroke);
                break;
            case ARROW:
                buildArrow(path, hw, hh);
                drawPath(canvas, doFill, doStroke);
                break;
            case PATH: {
                Path p = customPath(e);
                if (p != null) {
                    // Path data is authored in a width x height box with its origin at the top left.
                    canvas.translate(-hw, -hh);
                    drawGivenPath(canvas, p, doFill, doStroke);
                }
                break;
            }
            case TEXT:
                drawText(canvas, e, s);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    private void drawPath(Canvas canvas, boolean doFill, boolean doStroke) {
        drawGivenPath(canvas, path, doFill, doStroke);
    }

    private void drawGivenPath(Canvas canvas, Path p, boolean doFill, boolean doStroke) {
        if (doFill) {
            canvas.drawPath(p, fillPaint);
        }
        if (doStroke) {
            canvas.drawPath(p, strokePaint);
        }
    }

    private void drawText(Canvas canvas, Element e, ElementState s) {
        if (e.text == null) {
            return;
        }
        Typeface face = typeface(e.fontFamily, e.bold, e.italic);
        textPaint.setTypeface(face);
        textPaint.setTextSize((float) e.fontSize);
        textPaint.setLetterSpacing((float) e.letterSpacing);
        Paint.Align align = Paint.Align.CENTER;
        float x = 0;
        if ("left".equals(e.align)) {
            align = Paint.Align.LEFT;
            x = (float) (-s.width / 2);
        } else if ("right".equals(e.align)) {
            align = Paint.Align.RIGHT;
            x = (float) (s.width / 2);
        }
        textPaint.setTextAlign(align);
        String[] lines = e.text.split("\n", -1);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float pitch = (float) e.linePitch();
        float total = pitch * lines.length;
        float centerOffset = (fm.ascent + fm.descent) / 2f;

        if (e.hasBackground) {
            float widest = 0;
            for (String line : lines) {
                widest = Math.max(widest, textPaint.measureText(line));
            }
            float pad = (float) (e.fontSize * 0.3);
            float left;
            if (align == Paint.Align.LEFT) {
                left = x;
            } else if (align == Paint.Align.RIGHT) {
                left = x - widest;
            } else {
                left = x - widest / 2;
            }
            rect.set(left - pad, -total / 2 - pad * 0.5f, left + widest + pad, total / 2 + pad * 0.5f);
            backgroundPaint.setColor(Colors.withAlphaFactor(e.background, s.opacity));
            canvas.drawRoundRect(rect, pad, pad, backgroundPaint);
        }

        boolean outline = e.hasStroke && s.strokeWidth > 0;
        if (outline) {
            textStrokePaint.setTypeface(face);
            textStrokePaint.setTextSize((float) e.fontSize);
            textStrokePaint.setLetterSpacing((float) e.letterSpacing);
            textStrokePaint.setTextAlign(align);
            textStrokePaint.setStrokeWidth((float) s.strokeWidth);
            textStrokePaint.setColor(Colors.withAlphaFactor(s.stroke, s.opacity));
        }
        textPaint.setColor(Colors.withAlphaFactor(s.fill, s.opacity));
        for (int i = 0; i < lines.length; i++) {
            float baseline = -total / 2 + pitch * (i + 0.5f) - centerOffset;
            if (outline) {
                canvas.drawText(lines[i], x, baseline, textStrokePaint);
            }
            canvas.drawText(lines[i], x, baseline, textPaint);
        }
    }

    private Typeface typeface(String family, boolean bold, boolean italic) {
        String key = family + "|" + bold + "|" + italic;
        Typeface t = typefaces.get(key);
        if (t == null) {
            int style = bold ? (italic ? Typeface.BOLD_ITALIC : Typeface.BOLD)
                    : (italic ? Typeface.ITALIC : Typeface.NORMAL);
            t = Typeface.create(family == null ? "sans-serif" : family, style);
            typefaces.put(key, t);
        }
        return t;
    }

    private Path customPath(Element e) {
        if (e.pathData == null || badPaths.containsKey(e.id + e.pathData)) {
            return null;
        }
        String key = e.pathData;
        Path p = pathCache.get(key);
        if (p == null) {
            try {
                p = androidx.core.graphics.PathParser.createPathFromPathData(key);
            } catch (RuntimeException ex) {
                p = null;
            }
            if (p == null) {
                Log.w(TAG, "Unparseable path data on element " + e.id);
                badPaths.put(e.id + e.pathData, Boolean.TRUE);
                return null;
            }
            pathCache.put(key, p);
        }
        return p;
    }

    static void buildPolygon(Path out, int sides, float rx, float ry) {
        out.reset();
        for (int i = 0; i < sides; i++) {
            double a = -Math.PI / 2 + i * 2 * Math.PI / sides;
            float px = (float) (Math.cos(a) * rx);
            float py = (float) (Math.sin(a) * ry);
            if (i == 0) {
                out.moveTo(px, py);
            } else {
                out.lineTo(px, py);
            }
        }
        out.close();
    }

    static void buildStar(Path out, int points, float rx, float ry, float inner) {
        out.reset();
        int n = points * 2;
        for (int i = 0; i < n; i++) {
            double a = -Math.PI / 2 + i * Math.PI / points;
            float k = (i % 2 == 0) ? 1f : inner;
            float px = (float) (Math.cos(a) * rx * k);
            float py = (float) (Math.sin(a) * ry * k);
            if (i == 0) {
                out.moveTo(px, py);
            } else {
                out.lineTo(px, py);
            }
        }
        out.close();
    }

    /** Right-pointing block arrow filling a (2hw x 2hh) box. */
    static void buildArrow(Path out, float hw, float hh) {
        out.reset();
        float shaft = hh * 0.5f;
        float headStart = hw * 0.2f;
        out.moveTo(-hw, -shaft);
        out.lineTo(headStart, -shaft);
        out.lineTo(headStart, -hh);
        out.lineTo(hw, 0);
        out.lineTo(headStart, hh);
        out.lineTo(headStart, shaft);
        out.lineTo(-hw, shaft);
        out.close();
    }
}
