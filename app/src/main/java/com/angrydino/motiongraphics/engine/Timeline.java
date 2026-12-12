package com.angrydino.motiongraphics.engine;

import com.angrydino.motiongraphics.model.Project;

import java.util.Locale;

/** Maps project time to scenes and frames. Scenes play back to back in list order. */
public final class Timeline {

    private Timeline() {
    }

    /** Position inside a scene. */
    public static final class Position {
        public int sceneIndex;
        public double localTime;
    }

    /**
     * Locates the scene playing at global time t (seconds). Times past the end clamp to the last
     * instant of the last scene; negative times clamp to 0.
     */
    public static void locate(Project p, double t, Position out) {
        out.sceneIndex = 0;
        out.localTime = 0;
        if (p.scenes.isEmpty()) {
            return;
        }
        double time = Math.max(0, t);
        double acc = 0;
        for (int i = 0; i < p.scenes.size(); i++) {
            double d = p.scenes.get(i).duration;
            if (time < acc + d || i == p.scenes.size() - 1) {
                out.sceneIndex = i;
                out.localTime = Math.min(time - acc, d);
                return;
            }
            acc += d;
        }
    }

    /** Global start time of a scene in seconds. */
    public static double sceneStart(Project p, int sceneIndex) {
        double acc = 0;
        for (int i = 0; i < sceneIndex && i < p.scenes.size(); i++) {
            acc += p.scenes.get(i).duration;
        }
        return acc;
    }

    /** Time of a frame index at the project frame rate. */
    public static double frameTime(Project p, int frame) {
        return frame / (double) p.settings.fps;
    }

    /** Frame index containing time t. */
    public static int frameAt(Project p, double t) {
        return (int) Math.floor(t * p.settings.fps + 1e-9);
    }

    /** Formats seconds as m:ss.f for the player. */
    public static String formatTime(double seconds) {
        if (seconds < 0) {
            seconds = 0;
        }
        int tenths = (int) Math.floor(seconds * 10 + 1e-6);
        int mins = tenths / 600;
        int secs = (tenths / 10) % 60;
        int t = tenths % 10;
        return String.format(Locale.US, "%d:%02d.%d", mins, secs, t);
    }

    /** Formats a duration as a short label, e.g. "15s" or "1m 20s". */
    public static String formatDuration(double seconds) {
        int total = (int) Math.round(seconds);
        if (total < 60) {
            return total + "s";
        }
        int m = total / 60;
        int s = total % 60;
        return s == 0 ? m + "m" : m + "m " + s + "s";
    }
}
