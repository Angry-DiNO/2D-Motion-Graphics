package com.angrydino.motiongraphics.schema;

/** One problem found while parsing a project document. */
public final class ValidationIssue {

    public enum Severity { ERROR, WARNING }

    public final Severity severity;
    /** JSON location such as "scenes[0].elements[2].fill". */
    public final String path;
    public final String message;

    public ValidationIssue(Severity severity, String path, String message) {
        this.severity = severity;
        this.path = path;
        this.message = message;
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }

    @Override
    public String toString() {
        return (path == null || path.length() == 0 ? "" : path + ": ") + message;
    }
}
