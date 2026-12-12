package com.angrydino.motiongraphics.ui.common;

import android.view.View;

import com.google.android.material.snackbar.Snackbar;

/** Single place for transient user messages. */
public final class Messages {
    private Messages() {
    }

    public static void show(View anchor, String message) {
        Snackbar.make(anchor, message, Snackbar.LENGTH_LONG).show();
    }
}
