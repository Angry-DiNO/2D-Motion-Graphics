package com.angrydino.motiongraphics.ui.common;

import android.content.Context;
import android.text.format.DateUtils;

import java.util.Locale;

/** Small display formatters shared by screens. */
public final class Format {
    private Format() {
    }

    public static String relativeTime(Context c, long time) {
        if (time <= 0) {
            return "";
        }
        return DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString();
    }

    public static String bytes(long b) {
        if (b < 1024) {
            return b + " B";
        }
        if (b < 1024 * 1024) {
            return String.format(Locale.US, "%.1f KB", b / 1024.0);
        }
        return String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0));
    }
}
