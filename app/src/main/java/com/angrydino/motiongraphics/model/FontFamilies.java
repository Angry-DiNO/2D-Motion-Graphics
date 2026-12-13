package com.angrydino.motiongraphics.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Fonts the text engine accepts. These are the platform's built-in families, so nothing is bundled. */
public final class FontFamilies {

    public static final String DEFAULT = "sans-serif";
    public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            "sans-serif", "sans-serif-condensed", "serif", "monospace", "cursive", "casual"));

    private FontFamilies() {
    }

    public static boolean isSupported(String name) {
        return name != null && ALL.contains(name);
    }
}
