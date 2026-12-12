package com.angrydino.motiongraphics.model;

/** Output format of a project. */
public final class ProjectSettings {

    public static final int MIN_SIZE = 16;
    public static final int MAX_SIZE = 4096;
    public static final int[] SUPPORTED_FPS = {24, 30, 60};

    public int width = 1920;
    public int height = 1080;
    public int fps = 30;

    public ProjectSettings() {
    }

    public ProjectSettings(int width, int height, int fps) {
        this.width = width;
        this.height = height;
        this.fps = fps;
    }

    public static boolean isSupportedFps(int fps) {
        for (int f : SUPPORTED_FPS) {
            if (f == fps) {
                return true;
            }
        }
        return false;
    }

    /** Builds settings for an aspect ("16:9", "9:16", "1:1") and short side (720 or 1080). */
    public static ProjectSettings forFormat(String aspect, int shortSide, int fps) {
        int longSide = (int) Math.round(shortSide * 16 / 9.0);
        if ("9:16".equals(aspect)) {
            return new ProjectSettings(shortSide, longSide, fps);
        }
        if ("1:1".equals(aspect)) {
            return new ProjectSettings(shortSide, shortSide, fps);
        }
        return new ProjectSettings(longSide, shortSide, fps);
    }

    public String aspectLabel() {
        if (width == height) {
            return "1:1";
        }
        int g = gcd(width, height);
        return (width / g) + ":" + (height / g);
    }

    public ProjectSettings copy() {
        return new ProjectSettings(width, height, fps);
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.max(1, a);
    }
}
