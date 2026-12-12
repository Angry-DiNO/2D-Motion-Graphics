package com.angrydino.motiongraphics.ui.preview;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.angrydino.motiongraphics.MotionApp;
import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.data.StorageException;
import com.angrydino.motiongraphics.engine.Timeline;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.schema.ProjectJson;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;

/** Plays a stored project, with scrubbing and a read-only view of its JSON. */
public class PreviewActivity extends AppCompatActivity {

    public static final String EXTRA_PROJECT_ID = "project_id";

    private PlayerView player;
    private Slider seek;
    private ImageButton playButton;
    private TextView timeView;
    private TextView sceneView;
    private Project project;
    private boolean userSeeking;
    private int sceneCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_preview);
        player = (PlayerView) findViewById(R.id.player);
        seek = (Slider) findViewById(R.id.seek);
        playButton = (ImageButton) findViewById(R.id.btn_play);
        timeView = (TextView) findViewById(R.id.time);
        sceneView = (TextView) findViewById(R.id.scene_label);
        final MaterialToolbar toolbar = (MaterialToolbar) findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        final String id = getIntent().getStringExtra(EXTRA_PROJECT_ID);
        final MotionApp app = (MotionApp) getApplication();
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
                            Toast.makeText(PreviewActivity.this, getString(R.string.error_generic, err),
                                    Toast.LENGTH_LONG).show();
                            finish();
                            return;
                        }
                        bind(p, toolbar);
                    }
                });
            }
        });
    }

    private void bind(Project p, MaterialToolbar toolbar) {
        project = p;
        sceneCount = p.scenes.size();
        toolbar.setTitle(p.name);
        final double total = Math.max(0.1, p.durationSeconds());
        seek.setValueTo((float) total);
        seek.setValue(0f);
        player.setListener(new PlayerView.Listener() {
            @Override
            public void onTimeChanged(double seconds, int sceneIndex) {
                if (!userSeeking) {
                    seek.setValue((float) Math.min(seconds, total));
                }
                updateLabels(seconds, sceneIndex);
            }

            @Override
            public void onPlayStateChanged(boolean playing) {
                playButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
                playButton.setContentDescription(getString(playing ? R.string.preview_pause : R.string.preview_play));
            }
        });
        player.setProject(p);
        seek.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(Slider slider) {
                userSeeking = true;
                player.setPlaying(false);
            }

            @Override
            public void onStopTrackingTouch(Slider slider) {
                userSeeking = false;
            }
        });
        seek.addOnChangeListener(new Slider.OnChangeListener() {
            @Override
            public void onValueChange(Slider slider, float value, boolean fromUser) {
                if (fromUser) {
                    player.seekTo(value);
                }
            }
        });
        playButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                player.togglePlay();
            }
        });
        findViewById(R.id.btn_restart).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                player.seekTo(0);
            }
        });
        findViewById(R.id.btn_json).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showJson();
            }
        });
        updateLabels(0, 0);
    }

    private void updateLabels(double seconds, int sceneIndex) {
        if (project == null) {
            return;
        }
        timeView.setText(getString(R.string.preview_time, Timeline.formatTime(seconds),
                Timeline.formatTime(project.durationSeconds())));
        sceneView.setText(getString(R.string.preview_scene_label, sceneIndex + 1, sceneCount));
    }

    private void showJson() {
        if (project == null) {
            return;
        }
        final String json = ProjectJson.toJsonString(project, 2);
        View v = getLayoutInflater().inflate(R.layout.dialog_json, null);
        ((TextView) v.findViewById(R.id.json)).setText(json);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.preview_json_title)
                .setView(v)
                .setPositiveButton(R.string.preview_copy, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("project", json));
                        Toast.makeText(PreviewActivity.this, R.string.preview_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.ok, null)
                .show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        player.setPlaying(false);
    }
}
