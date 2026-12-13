package com.angrydino.motiongraphics.ui.home;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.PopupMenu;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.angrydino.motiongraphics.MotionApp;
import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.data.ExportHistory;
import com.angrydino.motiongraphics.data.ProjectRepository;
import com.angrydino.motiongraphics.data.ProjectSummary;
import com.angrydino.motiongraphics.data.StorageException;
import com.angrydino.motiongraphics.ui.common.Messages;
import com.angrydino.motiongraphics.ui.editor.EditorActivity;
import com.angrydino.motiongraphics.ui.history.ExportHistoryActivity;
import com.angrydino.motiongraphics.ui.preview.PreviewActivity;
import com.angrydino.motiongraphics.ui.settings.SettingsActivity;
import com.angrydino.motiongraphics.ui.templates.TemplatesActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.List;

/** Home dashboard: create, recent projects, quick actions. */
public class HomeActivity extends AppCompatActivity implements ProjectAdapter.Callbacks {

    private MotionApp app;
    private ProjectAdapter adapter;
    private View root;
    private ProjectSummary pendingExport;

    private final ActivityResultLauncher<String[]> importLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(),
                    new androidx.activity.result.ActivityResultCallback<Uri>() {
                        @Override
                        public void onActivityResult(Uri uri) {
                            if (uri != null) {
                                importFrom(uri);
                            }
                        }
                    });

    private final ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"),
                    new androidx.activity.result.ActivityResultCallback<Uri>() {
                        @Override
                        public void onActivityResult(Uri uri) {
                            ProjectSummary p = pendingExport;
                            pendingExport = null;
                            if (uri != null && p != null) {
                                exportTo(p, uri);
                            }
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = (MotionApp) getApplication();
        setContentView(R.layout.activity_home);
        root = findViewById(R.id.list);
        RecyclerView list = (RecyclerView) findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ProjectAdapter(this);
        list.setAdapter(adapter);
        ExtendedFloatingActionButton fab = (ExtendedFloatingActionButton) findViewById(R.id.fab_create);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new NewProjectSheet().show(getSupportFragmentManager(), "new_project");
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    void refresh() {
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                final List<ProjectSummary> list = app.getRepository().list();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()) {
                            adapter.setItems(list);
                        }
                    }
                });
            }
        });
    }

    // ---------------------------------------------------------------- adapter callbacks

    @Override
    public void onOpen(ProjectSummary p) {
        Intent i = new Intent(this, EditorActivity.class);
        i.putExtra(EditorActivity.EXTRA_PROJECT_ID, p.id);
        startActivity(i);
    }

    private void onPreview(ProjectSummary p) {
        Intent i = new Intent(this, PreviewActivity.class);
        i.putExtra(PreviewActivity.EXTRA_PROJECT_ID, p.id);
        startActivity(i);
    }

    @Override
    public void onMore(final ProjectSummary p, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        Menu m = menu.getMenu();
        m.add(0, 1, 0, R.string.project_open);
        m.add(0, 6, 1, R.string.project_preview);
        m.add(0, 2, 2, R.string.project_rename);
        m.add(0, 3, 3, R.string.project_duplicate);
        m.add(0, 4, 4, R.string.project_export);
        m.add(0, 5, 5, R.string.project_delete);
        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 1:
                        onOpen(p);
                        return true;
                    case 6:
                        onPreview(p);
                        return true;
                    case 2:
                        promptRename(p);
                        return true;
                    case 3:
                        duplicate(p);
                        return true;
                    case 4:
                        pendingExport = p;
                        exportLauncher.launch(fileNameFor(p.name));
                        return true;
                    case 5:
                        confirmDelete(p);
                        return true;
                    default:
                        return false;
                }
            }
        });
        menu.show();
    }

    @Override
    public void onQuickAction(int id) {
        switch (id) {
            case ProjectAdapter.ACTION_AI:
                showPlanned(R.string.action_ai_generator, R.string.planned_ai);
                break;
            case ProjectAdapter.ACTION_ASSETS:
                showPlanned(R.string.action_assets, R.string.planned_assets);
                break;
            case ProjectAdapter.ACTION_TEMPLATES:
                startActivity(new Intent(this, TemplatesActivity.class));
                break;
            case ProjectAdapter.ACTION_IMPORT:
                importLauncher.launch(new String[]{"application/json", "text/plain", "application/octet-stream"});
                break;
            case ProjectAdapter.ACTION_HISTORY:
                startActivity(new Intent(this, ExportHistoryActivity.class));
                break;
            case ProjectAdapter.ACTION_SETTINGS:
                startActivity(new Intent(this, SettingsActivity.class));
                break;
            default:
                break;
        }
    }

    private void showPlanned(int title, int body) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(body)
                .setPositiveButton(R.string.ok, null).show();
    }

    // ---------------------------------------------------------------- actions

    private void promptRename(final ProjectSummary p) {
        View v = getLayoutInflater().inflate(R.layout.dialog_rename, null);
        final TextInputLayout layout = (TextInputLayout) v.findViewById(R.id.layout);
        final TextInputEditText input = (TextInputEditText) v.findViewById(R.id.input);
        input.setText(p.name);
        input.setSelection(input.length());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.project_rename_title)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        String name = input.getText() == null ? "" : input.getText().toString().trim();
                        if (name.length() == 0) {
                            Messages.show(root, getString(R.string.error_name_required));
                            return;
                        }
                        rename(p, name);
                    }
                }).show();
        layout.setHint(getString(R.string.new_project_name));
    }

    private void rename(final ProjectSummary p, final String name) {
        runStorage(new StorageTask() {
            @Override
            public String run(ProjectRepository repo) throws StorageException {
                repo.rename(p.id, name);
                return getString(R.string.project_renamed);
            }
        });
    }

    private void duplicate(final ProjectSummary p) {
        runStorage(new StorageTask() {
            @Override
            public String run(ProjectRepository repo) throws StorageException {
                repo.duplicate(p.id, getString(R.string.project_copy_suffix, p.name));
                return getString(R.string.project_duplicated);
            }
        });
    }

    private void confirmDelete(final ProjectSummary p) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.project_delete_title)
                .setMessage(getString(R.string.project_delete_body, p.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.project_delete, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        runStorage(new StorageTask() {
                            @Override
                            public String run(ProjectRepository repo) throws StorageException {
                                repo.delete(p.id);
                                return getString(R.string.project_deleted);
                            }
                        });
                    }
                }).show();
    }

    private void exportTo(final ProjectSummary p, final Uri uri) {
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                String message;
                boolean ok = true;
                String detail = "";
                OutputStream out = null;
                try {
                    String json = app.getRepository().exportJson(p.id);
                    out = getContentResolver().openOutputStream(uri, "wt");
                    if (out == null) {
                        throw new IOException("The destination couldn't be opened.");
                    }
                    out.write(json.getBytes(Charset.forName("UTF-8")));
                    out.flush();
                    message = getString(R.string.export_success, p.name);
                } catch (StorageException e) {
                    ok = false;
                    detail = e.getMessage();
                    message = getString(R.string.export_failed, detail);
                } catch (IOException e) {
                    ok = false;
                    detail = String.valueOf(e.getMessage());
                    message = getString(R.string.export_failed, detail);
                } finally {
                    if (out != null) {
                        try {
                            out.close();
                        } catch (IOException ignored) {
                            // Already reported through the write path if it mattered.
                        }
                    }
                }
                app.getHistory().add(new ExportHistory.Entry(p.name, fileNameFor(p.name), "project",
                        System.currentTimeMillis(), ok, detail));
                showMessage(message);
            }
        });
    }

    private void importFrom(final Uri uri) {
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                String message;
                InputStream in = null;
                try {
                    in = getContentResolver().openInputStream(uri);
                    if (in == null) {
                        throw new IOException("open failed");
                    }
                    String json = ProjectRepository.readLimited(in);
                    com.angrydino.motiongraphics.model.Project p =
                            app.getRepository().importJson(json, getString(R.string.new_project_default_name));
                    message = getString(R.string.import_success, p.name);
                } catch (ProjectRepository.TooLargeException e) {
                    message = getString(R.string.import_error_too_large, ProjectRepository.MAX_IMPORT_BYTES / 1024);
                } catch (ProjectRepository.ImportException e) {
                    showImportError(e.getMessage());
                    return;
                } catch (StorageException e) {
                    message = getString(R.string.error_generic, e.getMessage());
                } catch (IOException e) {
                    message = getString(R.string.import_error_read);
                } finally {
                    if (in != null) {
                        try {
                            in.close();
                        } catch (IOException ignored) {
                            // Nothing to do.
                        }
                    }
                }
                showMessage(message);
                refresh();
            }
        });
    }

    private void showImportError(final String details) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                new MaterialAlertDialogBuilder(HomeActivity.this)
                        .setTitle(R.string.import_failed_title)
                        .setMessage(details)
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }
        });
    }

    interface StorageTask {
        String run(ProjectRepository repo) throws StorageException;
    }

    private void runStorage(final StorageTask task) {
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                String message;
                try {
                    message = task.run(app.getRepository());
                } catch (StorageException e) {
                    message = getString(R.string.error_generic, e.getMessage());
                }
                showMessage(message);
                refresh();
            }
        });
    }

    void showMessage(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing() && !isDestroyed()) {
                    Messages.show(root, message);
                }
            }
        });
    }

    static String fileNameFor(String name) {
        String base = name == null ? "project" : name.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
        if (base.length() == 0) {
            base = "project";
        }
        return base + ".json";
    }

    /** Used by the new-project sheet after it creates a project. */
    void onProjectCreated() {
        refresh();
    }

    MotionApp getApp() {
        return app;
    }
}
