package com.angrydino.motiongraphics.ui.settings;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.angrydino.motiongraphics.BuildConfig;
import com.angrydino.motiongraphics.MotionApp;
import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.core.theme.ThemeManager;
import com.angrydino.motiongraphics.data.ProjectRepository;
import com.angrydino.motiongraphics.ui.common.Format;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButtonToggleGroup;

/** Theme choice (light, dark, system), storage use and version. */
public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        MaterialButtonToggleGroup group = (MaterialButtonToggleGroup) findViewById(R.id.group_theme);
        int mode = ThemeManager.getMode(this);
        group.check(mode == ThemeManager.MODE_LIGHT ? R.id.theme_light
                : (mode == ThemeManager.MODE_DARK ? R.id.theme_dark : R.id.theme_system));
        group.addOnButtonCheckedListener(new MaterialButtonToggleGroup.OnButtonCheckedListener() {
            @Override
            public void onButtonChecked(MaterialButtonToggleGroup g, int checkedId, boolean isChecked) {
                if (!isChecked) {
                    return;
                }
                int m = checkedId == R.id.theme_light ? ThemeManager.MODE_LIGHT
                        : (checkedId == R.id.theme_dark ? ThemeManager.MODE_DARK : ThemeManager.MODE_SYSTEM);
                if (m != ThemeManager.getMode(SettingsActivity.this)) {
                    ThemeManager.setMode(SettingsActivity.this, m);
                }
            }
        });

        ((TextView) findViewById(R.id.version)).setText(getString(R.string.settings_version, BuildConfig.VERSION_NAME));
        final MotionApp app = (MotionApp) getApplication();
        final TextView storage = (TextView) findViewById(R.id.storage);
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                ProjectRepository repo = app.getRepository();
                final int count = repo.list().size();
                final long bytes = repo.totalBytes();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        storage.setText(getString(R.string.settings_storage_body, count, Format.bytes(bytes)));
                    }
                });
            }
        });
    }
}
