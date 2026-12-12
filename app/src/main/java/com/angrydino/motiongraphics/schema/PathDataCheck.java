package com.angrydino.motiongraphics.schema;

/** Lightweight structural check for SVG path data before it reaches the platform parser. */
public final class PathDataCheck {

    private static final String COMMANDS = "MmLlHhVvCcSsQqTtAaZz";

    private PathDataCheck() {
    }

    /** Returns null when the path looks valid, otherwise a message describing the problem. */
    public static String check(String data, int maxLength) {
        if (data == null || data.trim().length() == 0) {
            return "Required for path elements (SVG path data such as \"M0,0 L100,0 L50,80 Z\")";
        }
        if (data.length() > maxLength) {
            return "Path data is longer than " + maxLength + " characters";
        }
        String s = data.trim();
        char first = s.charAt(0);
        if (first != 'M' && first != 'm') {
            return "Path data must start with a move command (M or m)";
        }
        boolean sawNumber = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (COMMANDS.indexOf(ch) >= 0) {
                continue;
            }
            if ((ch >= '0' && ch <= '9')) {
                sawNumber = true;
                continue;
            }
            if (ch == '.' || ch == '-' || ch == '+' || ch == 'e' || ch == 'E' || ch == ',' || Character.isWhitespace(ch)) {
                continue;
            }
            return "Unexpected character '" + ch + "' at position " + i;
        }
        if (!sawNumber) {
            return "Path data contains no coordinates";
        }
        return null;
    }
}
