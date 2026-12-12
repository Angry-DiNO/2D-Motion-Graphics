package com.angrydino.motiongraphics.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.data.ProjectFactory;
import com.angrydino.motiongraphics.data.StorageException;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.model.ProjectSettings;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/** Bottom sheet that collects name, format and length, then creates and saves a project. */
public class NewProjectSheet extends BottomSheetDialogFragment {

    private TextInputLayout nameLayout;
    private TextInputEditText name;
    private MaterialButtonToggleGroup aspect;
    private MaterialButtonToggleGroup res;
    private MaterialButtonToggleGroup fps;
    private Slider duration;
    private TextView durationValue;
    private TextView sizeHint;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.sheet_new_project, container, false);
        nameLayout = (TextInputLayout) v.findViewById(R.id.name_layout);
        name = (TextInputEditText) v.findViewById(R.id.name);
        aspect = (MaterialButtonToggleGroup) v.findViewById(R.id.group_aspect);
        res = (MaterialButtonToggleGroup) v.findViewById(R.id.group_res);
        fps = (MaterialButtonToggleGroup) v.findViewById(R.id.group_fps);
        duration = (Slider) v.findViewById(R.id.duration);
        durationValue = (TextView) v.findViewById(R.id.duration_value);
        sizeHint = (TextView) v.findViewById(R.id.size_hint);
        if (savedInstanceState == null) {
            name.setText(R.string.new_project_default_name);
        }

        MaterialButtonToggleGroup.OnButtonCheckedListener update =
                new MaterialButtonToggleGroup.OnButtonCheckedListener() {
                    @Override
                    public void onButtonChecked(MaterialButtonToggleGroup group, int checkedId, boolean isChecked) {
                        updateHints();
                    }
                };
        aspect.addOnButtonCheckedListener(update);
        res.addOnButtonCheckedListener(update);
        duration.addOnChangeListener(new Slider.OnChangeListener() {
            @Override
            public void onValueChange(Slider slider, float value, boolean fromUser) {
                updateHints();
            }
        });
        v.findViewById(R.id.btn_create).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                create();
            }
        });
        updateHints();
        return v;
    }

    private ProjectSettings currentSettings() {
        int a = aspect.getCheckedButtonId();
        String aspectName = a == R.id.aspect_916 ? "9:16" : (a == R.id.aspect_11 ? "1:1" : "16:9");
        int shortSide = res.getCheckedButtonId() == R.id.res_720 ? 720 : 1080;
        int f = fps.getCheckedButtonId();
        int rate = f == R.id.fps_24 ? 24 : (f == R.id.fps_60 ? 60 : 30);
        return ProjectSettings.forFormat(aspectName, shortSide, rate);
    }

    private void updateHints() {
        ProjectSettings s = currentSettings();
        durationValue.setText(getString(R.string.new_project_duration_value, (int) duration.getValue()));
        sizeHint.setText(getString(R.string.new_project_size_hint, s.width, s.height));
    }

    private void create() {
        String text = name.getText() == null ? "" : name.getText().toString().trim();
        if (text.length() == 0) {
            nameLayout.setError(getString(R.string.error_name_required));
            return;
        }
        nameLayout.setError(null);
        final Project p = ProjectFactory.create(text, currentSettings(), (int) duration.getValue());
        final HomeActivity home = (HomeActivity) requireActivity();
        home.getApp().getIo().execute(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    home.getApp().getRepository().save(p);
                } catch (StorageException e) {
                    error = e.getMessage();
                }
                final String err = error;
                home.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (home.isFinishing() || home.isDestroyed()) {
                            return;
                        }
                        if (err != null) {
                            home.showMessage(home.getString(R.string.error_generic, err));
                        } else {
                            home.onProjectCreated();
                        }
                    }
                });
            }
        });
        dismiss();
    }
}
