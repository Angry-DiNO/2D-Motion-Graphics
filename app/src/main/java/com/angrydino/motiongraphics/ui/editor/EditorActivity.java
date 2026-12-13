package com.angrydino.motiongraphics.ui.editor;

import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.TypedArray;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.angrydino.motiongraphics.MotionApp;
import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.data.StorageException;
import com.angrydino.motiongraphics.editor.EditorSession;
import com.angrydino.motiongraphics.editor.ElementFactory;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.Scene;
import com.angrydino.motiongraphics.schema.PathDataCheck;
import com.angrydino.motiongraphics.ui.common.Messages;
import com.angrydino.motiongraphics.ui.preview.PreviewActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;
import java.util.Locale;

/**
 * The visual editor: canvas, shape palette, transport, and a bottom panel with the timeline,
 * properties and layers. All edits go through {@link EditorSession}; this class only wires the
 * views together, plays the animation, and autosaves.
 */
public class EditorActivity extends AppCompatActivity implements EditorSession.Listener,
        EditorCanvasView.Callbacks, TimelineView.Callbacks, LayersPanel.RenameRequest {

    public static final String EXTRA_PROJECT_ID = "project_id";

    private static final long AUTOSAVE_DELAY_MS = 800;
    private static final int MENU_UNDO = 1;
    private static final int MENU_REDO = 2;
    private static final int MENU_PREVIEW = 3;
    private static final int MENU_RENAME = 4;

    private MotionApp app;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private EditorSession session;
    private MaterialToolbar toolbar;
    private EditorCanvasView canvas;
    private TimelineView timeline;
    private ChipGroup sceneChips;
    private ImageButton playButton;
    private TextView timeLabel;
    private View panelTimeline;
    private View panelProperties;
    private View panelLayers;
    private View root;
    private int[] swatches;

    // Playback
    private boolean playing;
    private long playStartNanos;
    private double playStartPlayhead;
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!playing || session == null) {
                return;
            }
            double elapsed = (frameTimeNanos - playStartNanos) / 1e9;
            double total = session.getProject().durationSeconds();
            double t = playStartPlayhead + elapsed;
            if (t >= total) {
                session.setPlayhead(total);
                stopPlayback();
                return;
            }
            session.setPlayhead(t);
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    // Autosave
    private int savedRevision;
    private boolean saving;
    private boolean saveFailed;
    private final Runnable autosave = new Runnable() {
        @Override
        public void run() {
            saveNow();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = (MotionApp) getApplication();
        setContentView(R.layout.activity_editor);
        root = findViewById(R.id.canvas);
        toolbar = (MaterialToolbar) findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                flushAndFinish();
            }
        });

        TypedArray ta = getResources().obtainTypedArray(R.array.swatch_colors);
        swatches = new int[ta.length()];
        for (int i = 0; i < swatches.length; i++) {
            swatches[i] = ta.getColor(i, 0xFF000000);
        }
        ta.recycle();

        final String id = getIntent().getStringExtra(EXTRA_PROJECT_ID);
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                Project loaded = null;
                String error = null;
                try {
                    loaded = app.getRepository().load(id);
                } catch (StorageException e) {
                    error = e.getMessage();
                }
                final Project p = loaded;
                final String err = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (p == null) {
                            android.widget.Toast.makeText(EditorActivity.this,
                                    getString(R.string.editor_load_failed, err), android.widget.Toast.LENGTH_LONG).show();
                            finish();
                            return;
                        }
                        bind(p);
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------ setup

    private void bind(Project project) {
        session = new EditorSession(project);
        savedRevision = session.getRevision();

        canvas = (EditorCanvasView) findViewById(R.id.canvas);
        timeline = (TimelineView) findViewById(R.id.timeline);
        sceneChips = (ChipGroup) findViewById(R.id.scene_chips);
        playButton = (ImageButton) findViewById(R.id.btn_play);
        timeLabel = (TextView) findViewById(R.id.time);
        panelTimeline = findViewById(R.id.panel_timeline);
        panelProperties = findViewById(R.id.panel_properties);
        panelLayers = findViewById(R.id.panel_layers);

        canvas.bind(session, this);
        timeline.bind(session, this);
        new LayersPanel(this, (RecyclerView) findViewById(R.id.layers_list), findViewById(R.id.layers_empty),
                session, this);
        new PropertiesPanel(this, (LinearLayout) findViewById(R.id.props_content), session);
        session.addListener(this);

        buildMenu();
        buildPalette();
        buildTransport();
        buildTabs();
        rebuildSceneChips();
        refreshChrome();
        refreshStatus();
    }

    private void buildMenu() {
        Menu m = toolbar.getMenu();
        m.clear();
        add(m, MENU_UNDO, R.string.editor_undo, R.drawable.ic_undo);
        add(m, MENU_REDO, R.string.editor_redo, R.drawable.ic_redo);
        add(m, MENU_PREVIEW, R.string.editor_preview, R.drawable.ic_play);
        MenuItem rename = m.add(0, MENU_RENAME, 3, R.string.editor_rename_project);
        rename.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.setOnMenuItemClickListener(new MaterialToolbar.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case MENU_UNDO:
                        stopPlayback();
                        session.undo();
                        return true;
                    case MENU_REDO:
                        stopPlayback();
                        session.redo();
                        return true;
                    case MENU_PREVIEW:
                        openPreview();
                        return true;
                    case MENU_RENAME:
                        promptProjectName();
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void add(Menu m, int id, int title, int icon) {
        MenuItem item = m.add(0, id, id, title);
        item.setIcon(icon);
        item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
    }

    private void buildPalette() {
        LinearLayout strip = (LinearLayout) findViewById(R.id.shape_strip);
        ElementType[] types = new ElementType[]{ElementType.TEXT, ElementType.RECTANGLE, ElementType.ROUNDED_RECTANGLE,
                ElementType.SQUARE, ElementType.CIRCLE, ElementType.ELLIPSE, ElementType.LINE, ElementType.POLYGON,
                ElementType.STAR, ElementType.ARROW, ElementType.PATH};
        for (final ElementType type : types) {
            ImageButton b = new ImageButton(this, null,
                    com.google.android.material.R.attr.materialIconButtonStyle);
            b.setImageResource(LayersPanel.iconFor(type));
            b.setContentDescription(getString(labelFor(type)));
            int size = getResources().getDimensionPixelSize(R.dimen.editor_icon_button);
            b.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    stopPlayback();
                    Project p = session.getProject();
                    addShape(type, p.settings.width / 2.0, p.settings.height / 2.0);
                }
            });
            b.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    ClipData data = ClipData.newPlainText(EditorCanvasView.DRAG_LABEL, type.jsonName());
                    return v.startDragAndDrop(data, new View.DragShadowBuilder(v), null, 0);
                }
            });
            strip.addView(b);
        }
    }

    static int labelFor(ElementType t) {
        switch (t) {
            case CIRCLE:
                return R.string.shape_circle;
            case RECTANGLE:
                return R.string.shape_rectangle;
            case ROUNDED_RECTANGLE:
                return R.string.shape_rounded_rectangle;
            case SQUARE:
                return R.string.shape_square;
            case ELLIPSE:
                return R.string.shape_ellipse;
            case LINE:
                return R.string.shape_line;
            case POLYGON:
                return R.string.shape_polygon;
            case STAR:
                return R.string.shape_star;
            case ARROW:
                return R.string.shape_arrow;
            case PATH:
                return R.string.shape_path;
            default:
                return R.string.shape_text;
        }
    }

    private void buildTransport() {
        findViewById(R.id.btn_prev).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPlayback();
                session.stepFrames(-1);
            }
        });
        findViewById(R.id.btn_next).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPlayback();
                session.stepFrames(1);
            }
        });
        playButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (playing) {
                    stopPlayback();
                } else {
                    startPlayback();
                }
            }
        });
        findViewById(R.id.btn_zoom_in).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                timeline.zoomBy(1.4f);
            }
        });
        findViewById(R.id.btn_zoom_out).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                timeline.zoomBy(1f / 1.4f);
            }
        });
        findViewById(R.id.btn_fit).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                canvas.fit();
            }
        });
    }

    private void buildTabs() {
        MaterialButtonToggleGroup tabs = (MaterialButtonToggleGroup) findViewById(R.id.tabs);
        tabs.addOnButtonCheckedListener(new MaterialButtonToggleGroup.OnButtonCheckedListener() {
            @Override
            public void onButtonChecked(MaterialButtonToggleGroup g, int checkedId, boolean isChecked) {
                if (isChecked) {
                    showTab(checkedId);
                }
            }
        });
        showTab(tabs.getCheckedButtonId());
    }

    private void showTab(int id) {
        panelTimeline.setVisibility(id == R.id.tab_timeline ? View.VISIBLE : View.GONE);
        panelProperties.setVisibility(id == R.id.tab_properties ? View.VISIBLE : View.GONE);
        panelLayers.setVisibility(id == R.id.tab_layers ? View.VISIBLE : View.GONE);
    }

    // ------------------------------------------------------------------ adding shapes

    private void addShape(ElementType type, double x, double y) {
        if (type == ElementType.PATH) {
            promptPath(x, y);
            return;
        }
        placeShape(type, x, y, null);
    }

    private void placeShape(ElementType type, double x, double y, String pathData) {
        int fill = swatches[(session.currentScene().elements.size() + 3) % swatches.length];
        Element e = ElementFactory.create(type, x, y, session.getProject().settings, fill);
        if (pathData != null) {
            e.pathData = pathData;
        }
        session.addElement(e);
        session.select(e.id);
    }

    private void promptPath(final double x, final double y) {
        View v = getLayoutInflater().inflate(R.layout.dialog_rename, null);
        final TextInputLayout layout = (TextInputLayout) v.findViewById(R.id.layout);
        final TextInputEditText input = (TextInputEditText) v.findViewById(R.id.input);
        layout.setHint(getString(R.string.editor_path_hint));
        input.setText(ElementFactory.SAMPLE_PATH);
        input.setMaxLines(4);
        input.setSingleLine(false);
        input.setFilters(new android.text.InputFilter[0]);
        final androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.editor_path_title)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.editor_path_add, null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View b) {
                        String data = input.getText() == null ? "" : input.getText().toString().trim();
                        String problem = PathDataCheck.check(data, 20000);
                        if (problem != null) {
                            layout.setError(getString(R.string.editor_path_invalid, problem));
                            return;
                        }
                        placeShape(ElementType.PATH, x, y, data);
                        dialog.dismiss();
                    }
                });
            }
        });
        dialog.show();
    }

    // ------------------------------------------------------------------ canvas / timeline callbacks

    @Override
    public void onUserInteraction() {
        stopPlayback();
    }

    @Override
    public void onDropShape(ElementType type, double x, double y) {
        stopPlayback();
        addShape(type, x, y);
    }

    @Override
    public void onRenameRequested(final Element element) {
        View v = getLayoutInflater().inflate(R.layout.dialog_rename, null);
        final TextInputEditText input = (TextInputEditText) v.findViewById(R.id.input);
        ((TextInputLayout) v.findViewById(R.id.layout)).setHint(getString(R.string.prop_name));
        input.setText(element.name == null ? "" : element.name);
        input.setSelection(input.length());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.layer_rename_title)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String name = input.getText() == null ? "" : input.getText().toString().trim();
                        if (name.length() > 0) {
                            session.rename(element.id, name);
                        }
                    }
                }).show();
    }

    private void promptProjectName() {
        View v = getLayoutInflater().inflate(R.layout.dialog_rename, null);
        final TextInputEditText input = (TextInputEditText) v.findViewById(R.id.input);
        input.setText(session.getProject().name);
        input.setSelection(input.length());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.project_rename_title)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String name = input.getText() == null ? "" : input.getText().toString().trim();
                        if (name.length() == 0) {
                            Messages.show(root, getString(R.string.error_name_required));
                            return;
                        }
                        session.renameProject(name);
                    }
                }).show();
    }

    // ------------------------------------------------------------------ session listener

    @Override
    public void onDocumentChanged() {
        rebuildSceneChips();
        refreshChrome();
        scheduleAutosave();
    }

    @Override
    public void onSelectionChanged() {
        // Selecting a layer on the canvas reveals nothing automatically; the tabs stay where they are.
    }

    @Override
    public void onPlayheadChanged() {
        refreshTime();
        syncSceneChip();
    }

    private String lastChipKey = "";

    private void rebuildSceneChips() {
        List<Scene> scenes = session.getProject().scenes;
        StringBuilder key = new StringBuilder();
        for (Scene s : scenes) {
            key.append(s.id).append('|');
        }
        if (key.toString().equals(lastChipKey) && sceneChips.getChildCount() == scenes.size() + 1) {
            syncSceneChip();
            return;
        }
        lastChipKey = key.toString();
        sceneChips.setOnCheckedStateChangeListener(null);
        sceneChips.removeAllViews();
        for (int i = 0; i < scenes.size(); i++) {
            Chip chip = new Chip(this, null, com.google.android.material.R.attr.chipStyle);
            chip.setId(View.generateViewId());
            chip.setCheckable(true);
            chip.setText(scenes.get(i).name != null && scenes.get(i).name.length() > 0
                    ? scenes.get(i).name : getString(R.string.editor_scene_chip, i + 1));
            chip.setTag(Integer.valueOf(i));
            sceneChips.addView(chip);
        }
        Chip addChip = new Chip(this, null, com.google.android.material.R.attr.chipStyle);
        addChip.setId(View.generateViewId());
        addChip.setCheckable(false);
        addChip.setText(R.string.editor_add_scene);
        addChip.setChipIconResource(R.drawable.ic_add);
        addChip.setContentDescription(getString(R.string.editor_add_scene));
        addChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPlayback();
                session.addScene(session.currentScene().background);
            }
        });
        sceneChips.addView(addChip);
        syncSceneChip();
        sceneChips.setOnCheckedStateChangeListener(new ChipGroup.OnCheckedStateChangeListener() {
            @Override
            public void onCheckedChanged(ChipGroup group, List<Integer> checkedIds) {
                if (checkedIds.isEmpty()) {
                    return;
                }
                Object tag = group.findViewById(checkedIds.get(0)).getTag();
                if (tag instanceof Integer && ((Integer) tag).intValue() != session.getSceneIndex()) {
                    stopPlayback();
                    session.selectScene(((Integer) tag).intValue());
                }
            }
        });
    }

    private void syncSceneChip() {
        if (sceneChips == null) {
            return;
        }
        int index = session.getSceneIndex();
        for (int i = 0; i < sceneChips.getChildCount(); i++) {
            View c = sceneChips.getChildAt(i);
            if (c.getTag() instanceof Integer && ((Integer) c.getTag()).intValue() == index) {
                if (!((Chip) c).isChecked()) {
                    ((Chip) c).setChecked(true);
                }
                return;
            }
        }
    }

    private void refreshChrome() {
        toolbar.setTitle(session.getProject().name);
        setEnabled(MENU_UNDO, session.canUndo());
        setEnabled(MENU_REDO, session.canRedo());
        refreshTime();
    }

    private void setEnabled(int id, boolean enabled) {
        MenuItem item = toolbar.getMenu().findItem(id);
        if (item != null) {
            item.setEnabled(enabled);
            if (item.getIcon() != null) {
                item.getIcon().mutate().setAlpha(enabled ? 255 : 90);
            }
        }
    }

    private void refreshTime() {
        timeLabel.setText(getString(R.string.editor_time_label, clock(session.getPlayhead()),
                clock(session.getProject().durationSeconds())));
    }

    static String clock(double seconds) {
        int cs = (int) Math.round(Math.max(0, seconds) * 100);
        return String.format(Locale.US, "%d:%02d.%02d", cs / 6000, (cs / 100) % 60, cs % 100);
    }

    // ------------------------------------------------------------------ playback

    private void startPlayback() {
        double total = session.getProject().durationSeconds();
        if (session.getPlayhead() >= total - 1e-6) {
            session.setPlayhead(0);
        }
        playing = true;
        playStartPlayhead = session.getPlayhead();
        playStartNanos = System.nanoTime();
        playButton.setImageResource(R.drawable.ic_pause);
        playButton.setContentDescription(getString(R.string.preview_pause));
        // The first callback's frame time replaces the start time so the clocks agree.
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (playing) {
                    playStartNanos = frameTimeNanos;
                    Choreographer.getInstance().postFrameCallback(frameCallback);
                }
            }
        });
    }

    private void stopPlayback() {
        if (!playing) {
            return;
        }
        playing = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        if (playButton != null) {
            playButton.setImageResource(R.drawable.ic_play);
            playButton.setContentDescription(getString(R.string.preview_play));
        }
    }

    // ------------------------------------------------------------------ autosave

    private void scheduleAutosave() {
        handler.removeCallbacks(autosave);
        handler.postDelayed(autosave, AUTOSAVE_DELAY_MS);
        refreshStatus();
    }

    private void refreshStatus() {
        if (session == null) {
            return;
        }
        boolean dirty = session.getRevision() != savedRevision;
        if (saveFailed) {
            toolbar.setSubtitle(R.string.editor_save_failed);
        } else if (dirty || saving) {
            toolbar.setSubtitle(R.string.editor_saving);
        } else {
            toolbar.setSubtitle(R.string.editor_saved);
        }
    }

    /** Saves the current document if it changed since the last successful save. */
    private void saveNow() {
        handler.removeCallbacks(autosave);
        if (session == null || session.getRevision() == savedRevision || saving) {
            if (saving && session != null && session.getRevision() != savedRevision) {
                handler.postDelayed(autosave, AUTOSAVE_DELAY_MS);
            }
            return;
        }
        final int revision = session.getRevision();
        final Project snapshot = session.getProject().copy();
        saving = true;
        refreshStatus();
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    app.getRepository().save(snapshot);
                } catch (StorageException e) {
                    error = e.getMessage() == null ? "" : e.getMessage();
                }
                final String err = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        saving = false;
                        if (err == null) {
                            savedRevision = revision;
                            saveFailed = false;
                        } else {
                            saveFailed = true;
                            if (!isDestroyed()) {
                                Messages.show(root, getString(R.string.editor_save_failed_msg, err));
                            }
                        }
                        if (!isDestroyed()) {
                            refreshStatus();
                            if (session != null && session.getRevision() != savedRevision && !saveFailed) {
                                handler.postDelayed(autosave, AUTOSAVE_DELAY_MS);
                            }
                        }
                    }
                });
            }
        });
    }

    private void flushAndFinish() {
        saveNow();
        finish();
    }

    private void openPreview() {
        stopPlayback();
        saveNow();
        Intent i = new Intent(this, PreviewActivity.class);
        i.putExtra(PreviewActivity.EXTRA_PROJECT_ID, session.getProject().id);
        startActivity(i);
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onPause() {
        super.onPause();
        stopPlayback();
        saveNow();
    }

    @Override
    protected void onStop() {
        super.onStop();
        saveNow();
    }

    @Override
    protected void onDestroy() {
        stopPlayback();
        handler.removeCallbacks(autosave);
        super.onDestroy();
    }
}
