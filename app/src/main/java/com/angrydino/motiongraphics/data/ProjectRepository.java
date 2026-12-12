package com.angrydino.motiongraphics.data;

import android.content.Context;

import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.schema.ParseResult;
import com.angrydino.motiongraphics.schema.ProjectJson;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Stores each project as a versioned JSON file in app-private storage (filesDir/projects).
 * Writes go to a temp file first and are renamed into place, so a crash or a full disk never
 * leaves a half-written project. Call from a background thread.
 */
public final class ProjectRepository {

    public static final int MAX_IMPORT_BYTES = 5 * 1024 * 1024;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final File dir;

    public ProjectRepository(Context context) {
        this(new File(context.getFilesDir(), "projects"));
    }

    /** Visible for tests. */
    public ProjectRepository(File dir) {
        this.dir = dir;
    }

    public synchronized List<ProjectSummary> list() {
        List<ProjectSummary> out = new ArrayList<ProjectSummary>();
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.getName().endsWith(".json")) {
                    continue;
                }
                try {
                    Project p = readFile(f);
                    out.add(new ProjectSummary(p.id, p.name, p.durationSeconds(), p.scenes.size(),
                            p.settings.width, p.settings.height, p.modifiedAt, p));
                } catch (StorageException e) {
                    // A corrupt file must not hide every other project; it is skipped in the list.
                    android.util.Log.w("ProjectRepository", "Skipping unreadable project " + f.getName()
                            + ": " + e.getMessage());
                }
            }
        }
        Collections.sort(out, new Comparator<ProjectSummary>() {
            @Override
            public int compare(ProjectSummary a, ProjectSummary b) {
                return a.modifiedAt < b.modifiedAt ? 1 : (a.modifiedAt == b.modifiedAt ? 0 : -1);
            }
        });
        return out;
    }

    public synchronized Project load(String id) throws StorageException {
        File f = fileFor(id);
        if (!f.exists()) {
            throw new StorageException("The project no longer exists on this device.");
        }
        return readFile(f);
    }

    /** Saves a project, stamping modifiedAt, and assigning id/createdAt if they are missing. */
    public synchronized void save(Project p) throws StorageException {
        long now = System.currentTimeMillis();
        if (p.id == null || p.id.length() == 0) {
            p.id = Project.newId();
        }
        if (p.createdAt == 0) {
            p.createdAt = now;
        }
        p.modifiedAt = now;
        byte[] bytes = ProjectJson.toJsonString(p, 0).getBytes(UTF8);
        writeAtomically(fileFor(p.id), bytes);
    }

    public synchronized void delete(String id) throws StorageException {
        File f = fileFor(id);
        if (f.exists() && !f.delete()) {
            throw new StorageException("The project file couldn't be deleted.");
        }
    }

    public synchronized Project rename(String id, String newName) throws StorageException {
        Project p = load(id);
        p.name = newName;
        save(p);
        return p;
    }

    public synchronized Project duplicate(String id, String newName) throws StorageException {
        Project p = load(id).copy();
        p.id = Project.newId();
        p.name = newName;
        p.createdAt = 0;
        save(p);
        return p;
    }

    /**
     * Parses and stores a project document as a new project (fresh id so it never overwrites).
     *
     * @throws ImportException with the validation report when the document is invalid
     */
    public synchronized Project importJson(String json, String fallbackName) throws ImportException, StorageException {
        ParseResult r = ProjectJson.parse(json);
        if (!r.isValid()) {
            throw new ImportException(r);
        }
        Project p = r.getProject();
        p.id = Project.newId();
        p.createdAt = 0;
        if (p.name == null || p.name.trim().length() == 0) {
            p.name = fallbackName;
        }
        save(p);
        return p;
    }

    /** Serialized JSON text of a stored project. */
    public synchronized String exportJson(String id) throws StorageException {
        return ProjectJson.toJsonString(load(id), 2);
    }

    public synchronized long totalBytes() {
        long total = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                total += f.length();
            }
        }
        return total;
    }

    /** Reads at most MAX_IMPORT_BYTES from a stream and decodes it as UTF-8. */
    public static String readLimited(InputStream in) throws IOException, TooLargeException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) != -1) {
            buf.write(chunk, 0, n);
            if (buf.size() > MAX_IMPORT_BYTES) {
                throw new TooLargeException();
            }
        }
        return new String(buf.toByteArray(), UTF8);
    }

    private Project readFile(File f) throws StorageException {
        InputStream in = null;
        try {
            in = new FileInputStream(f);
            String json = readLimited(in);
            ParseResult r = ProjectJson.parse(json);
            if (!r.isValid()) {
                throw new StorageException("The project file is damaged:\n" + r.describeErrors(5));
            }
            Project p = r.getProject();
            if (p.id == null) {
                p.id = f.getName().substring(0, f.getName().length() - 5);
            }
            if (p.name == null) {
                p.name = p.id;
            }
            return p;
        } catch (TooLargeException e) {
            throw new StorageException("The project file is unexpectedly large.");
        } catch (IOException e) {
            throw new StorageException("The project file couldn't be read.", e);
        } finally {
            closeQuietly(in);
        }
    }

    private File fileFor(String id) throws StorageException {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new StorageException("Invalid project id.");
        }
        return new File(dir, id + ".json");
    }

    private void writeAtomically(File target, byte[] bytes) throws StorageException {
        if (!dir.exists() && !dir.mkdirs()) {
            throw new StorageException("Storage folder couldn't be created. Check free space.");
        }
        File tmp = new File(dir, target.getName() + ".tmp");
        OutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            out.write(bytes);
            out.flush();
            ((FileOutputStream) out).getFD().sync();
            out.close();
            out = null;
            if (!tmp.renameTo(target)) {
                throw new IOException("rename failed");
            }
        } catch (IOException e) {
            tmp.delete();
            throw new StorageException("Saving failed. The device may be out of storage space.", e);
        } finally {
            closeQuietly(out);
        }
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
                // Nothing useful to do when closing fails.
            }
        }
    }

    /** Thrown when imported content is not a valid project. */
    public static final class ImportException extends Exception {
        private final ParseResult result;

        public ImportException(ParseResult result) {
            super(result.describeErrors(6));
            this.result = result;
        }

        public ParseResult getResult() {
            return result;
        }
    }

    public static final class TooLargeException extends Exception {
    }
}
