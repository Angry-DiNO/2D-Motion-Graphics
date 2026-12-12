package com.angrydino.motiongraphics.ui.preview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.View;

import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.render.FrameRenderer;

/**
 * Plays a project in real time. Time advances from the display clock, so playback speed stays
 * correct even if frames are dropped; the frame shown is always the one for the current time.
 */
public class PlayerView extends View {

    public interface Listener {
        void onTimeChanged(double seconds, int sceneIndex);

        void onPlayStateChanged(boolean playing);
    }

    private final FrameRenderer renderer = new FrameRenderer();
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private Project project;
    private double time;
    private boolean playing;
    private long lastNanos;
    private Listener listener;

    private final Choreographer.FrameCallback callback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!playing || project == null) {
                return;
            }
            if (lastNanos != 0) {
                time += (frameTimeNanos - lastNanos) / 1e9;
            }
            lastNanos = frameTimeNanos;
            double total = project.durationSeconds();
            if (time >= total) {
                time = total;
                playing = false;
                lastNanos = 0;
                notifyPlayState();
            }
            notifyTime();
            invalidate();
            if (playing) {
                Choreographer.getInstance().postFrameCallback(this);
            }
        }
    };

    public PlayerView(Context context) {
        super(context);
        init();
    }

    public PlayerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f);
        borderPaint.setColor(0x33808080);
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void setProject(Project p) {
        this.project = p;
        this.time = 0;
        setPlaying(false);
        invalidate();
        notifyTime();
    }

    public double getTime() {
        return time;
    }

    public boolean isPlaying() {
        return playing;
    }

    public void seekTo(double seconds) {
        if (project == null) {
            return;
        }
        time = Math.max(0, Math.min(seconds, project.durationSeconds()));
        lastNanos = 0;
        invalidate();
        notifyTime();
    }

    public void togglePlay() {
        if (project == null) {
            return;
        }
        if (!playing && time >= project.durationSeconds()) {
            time = 0;
        }
        setPlaying(!playing);
    }

    public void setPlaying(boolean play) {
        if (play == playing) {
            return;
        }
        playing = play;
        lastNanos = 0;
        if (play) {
            Choreographer.getInstance().postFrameCallback(callback);
        } else {
            Choreographer.getInstance().removeFrameCallback(callback);
        }
        notifyPlayState();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Choreographer.getInstance().removeFrameCallback(callback);
        playing = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (project == null) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        float pa = project.settings.width / (float) project.settings.height;
        float va = w / (float) h;
        int dw = w;
        int dh = h;
        if (pa > va) {
            dh = Math.round(w / pa);
        } else {
            dw = Math.round(h * pa);
        }
        float left = (w - dw) / 2f;
        float top = (h - dh) / 2f;
        canvas.save();
        canvas.translate(left, top);
        clip.reset();
        clip.addRoundRect(0, 0, dw, dh, 24f, 24f, Path.Direction.CW);
        canvas.clipPath(clip);
        renderer.render(project, time, canvas, dw, dh);
        canvas.restore();
        canvas.drawRoundRect(left, top, left + dw, top + dh, 24f, 24f, borderPaint);
    }

    private void notifyTime() {
        if (listener != null && project != null) {
            // Scene index is recomputed by the renderer on draw; the listener reads it lazily.
            listener.onTimeChanged(time, renderer.lastSceneIndex());
        }
    }

    private void notifyPlayState() {
        if (listener != null) {
            listener.onPlayStateChanged(playing);
        }
    }
}
