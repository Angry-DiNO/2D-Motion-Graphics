package com.angrydino.motiongraphics;

import android.app.Application;

import com.angrydino.motiongraphics.core.theme.ThemeManager;
import com.angrydino.motiongraphics.data.ExportHistory;
import com.angrydino.motiongraphics.data.ProjectRepository;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Application root: applies the saved theme and owns shared singletons. */
public class MotionApp extends Application {

    private ProjectRepository repository;
    private ExportHistory history;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate() {
        super.onCreate();
        ThemeManager.applySaved(this);
        repository = new ProjectRepository(this);
        history = new ExportHistory(this);
    }

    public ProjectRepository getRepository() {
        return repository;
    }

    public ExportHistory getHistory() {
        return history;
    }

    /** Single background thread for storage work, so saves never run concurrently. */
    public ExecutorService getIo() {
        return io;
    }
}
