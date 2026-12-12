package com.angrydino.motiongraphics.schema;

import com.angrydino.motiongraphics.model.Project;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Outcome of parsing: a project when there are no errors, plus every issue found. */
public final class ParseResult {

    private final Project project;
    private final List<ValidationIssue> issues;

    ParseResult(Project project, List<ValidationIssue> issues) {
        this.project = project;
        this.issues = Collections.unmodifiableList(new ArrayList<ValidationIssue>(issues));
    }

    /** The parsed project, or null when {@link #isValid()} is false. */
    public Project getProject() {
        return project;
    }

    public List<ValidationIssue> getIssues() {
        return issues;
    }

    public boolean isValid() {
        return project != null;
    }

    public List<ValidationIssue> getErrors() {
        List<ValidationIssue> out = new ArrayList<ValidationIssue>();
        for (ValidationIssue i : issues) {
            if (i.isError()) {
                out.add(i);
            }
        }
        return out;
    }

    public List<ValidationIssue> getWarnings() {
        List<ValidationIssue> out = new ArrayList<ValidationIssue>();
        for (ValidationIssue i : issues) {
            if (!i.isError()) {
                out.add(i);
            }
        }
        return out;
    }

    /** Human-readable list of errors, capped at maxLines with a trailing count. */
    public String describeErrors(int maxLines) {
        List<ValidationIssue> errors = getErrors();
        StringBuilder b = new StringBuilder();
        int shown = Math.min(maxLines, errors.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) {
                b.append('\n');
            }
            b.append("• ").append(errors.get(i).toString());
        }
        if (errors.size() > shown) {
            b.append("\n…and ").append(errors.size() - shown).append(" more");
        }
        return b.toString();
    }
}
