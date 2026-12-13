package com.angrydino.motiongraphics.ui.editor;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.editor.EditorSession;
import com.angrydino.motiongraphics.engine.ElementState;
import com.angrydino.motiongraphics.model.AnimatableProperty;
import com.angrydino.motiongraphics.model.Colors;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.angrydino.motiongraphics.model.FontFamilies;
import com.angrydino.motiongraphics.model.Scene;
import com.angrydino.motiongraphics.schema.PathDataCheck;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Properties of the selected layer, or of the scene when nothing is selected. Controls are built
 * for the selection and refreshed in place as the document or playhead changes, so a field that
 * is being typed into is never overwritten.
 */
public final class PropertiesPanel implements EditorSession.Listener {

    private interface Refresher {
        void refresh(Element e, ElementState s);
    }

    private final Context context;
    private final LinearLayout root;
    private final EditorSession session;
    private final LayoutInflater inflater;
    private final float density;
    private final int[] swatches;
    private final List<Refresher> refreshers = new ArrayList<Refresher>();
    private String builtKey = "";

    public PropertiesPanel(Context context, LinearLayout root, EditorSession session) {
        this.context = context;
        this.root = root;
        this.session = session;
        this.inflater = LayoutInflater.from(context);
        this.density = context.getResources().getDisplayMetrics().density;
        TypedArray ta = context.getResources().obtainTypedArray(R.array.swatch_colors);
        swatches = new int[ta.length()];
        for (int i = 0; i < swatches.length; i++) {
            swatches[i] = ta.getColor(i, 0xFF000000);
        }
        ta.recycle();
        session.addListener(this);
        sync();
    }

    public int[] getSwatches() {
        return swatches;
    }

    // ------------------------------------------------------------------ sync

    @Override
    public void onDocumentChanged() {
        sync();
    }

    @Override
    public void onSelectionChanged() {
        sync();
    }

    @Override
    public void onPlayheadChanged() {
        sync();
    }

    private String keyNow() {
        Element e = session.selected();
        if (e == null) {
            return "scene|" + session.getSceneIndex() + "|" + session.getProject().scenes.size();
        }
        return e.id + "|" + e.type + "|" + e.locked;
    }

    private void sync() {
        String key = keyNow();
        if (!key.equals(builtKey)) {
            build();
            builtKey = key;
        } else if (root.isShown()) {
            refresh();
        }
    }

    private void refresh() {
        Element e = session.selected();
        ElementState s = e == null ? null : session.stateOf(e);
        for (Refresher r : refreshers) {
            r.refresh(e, s);
        }
    }

    private void build() {
        root.removeAllViews();
        refreshers.clear();
        Element e = session.selected();
        if (e == null) {
            buildScene();
        } else {
            buildElement(e);
        }
        refresh();
    }

    // ------------------------------------------------------------------ scene

    private void buildScene() {
        final Scene scene = session.currentScene();
        header(R.string.prop_scene);
        root.addView(textField(R.string.prop_scene_name, scene.name == null ? "" : scene.name, false,
                new TextCommit() {
                    @Override
                    public void commit(String value) {
                        session.renameScene(value);
                    }
                }));
        LinearLayout row = row();
        row.addView(numberField(R.string.prop_scene_duration, "sceneDuration"));
        root.addView(row);
        colorRow(R.string.prop_background, "scene", false, null);
        TextView info = new TextView(context);
        info.setTextAppearance(R.style.TextAppearance_Motion_Label);
        info.setText(context.getString(R.string.prop_project_info, session.getProject().settings.width,
                session.getProject().settings.height, session.getProject().settings.fps));
        root.addView(info, topMargin(12));

        header(R.string.prop_scene_actions);
        LinearLayout actions = row();
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.addView(textButton(R.string.prop_duplicate_scene, R.drawable.ic_copy, true, new Runnable() {
            @Override
            public void run() {
                session.duplicateScene();
            }
        }));
        actions.addView(textButton(R.string.prop_move_scene_earlier, R.drawable.ic_arrow_up,
                session.getSceneIndex() > 0, new Runnable() {
                    @Override
                    public void run() {
                        session.moveScene(-1);
                    }
                }));
        actions.addView(textButton(R.string.prop_move_scene_later, R.drawable.ic_arrow_down,
                session.getSceneIndex() < session.getProject().scenes.size() - 1, new Runnable() {
                    @Override
                    public void run() {
                        session.moveScene(1);
                    }
                }));
        actions.addView(textButton(R.string.prop_delete_scene, R.drawable.ic_delete,
                session.getProject().scenes.size() > 1, new Runnable() {
                    @Override
                    public void run() {
                        session.deleteScene();
                    }
                }));
        root.addView(actions);
    }

    // ------------------------------------------------------------------ element

    private void buildElement(final Element e) {
        if (e.locked) {
            LinearLayout notice = row();
            notice.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView msg = new TextView(context);
            msg.setTextAppearance(R.style.TextAppearance_Motion_Body);
            msg.setText(R.string.editor_locked_notice);
            notice.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            MaterialButton unlock = new MaterialButton(context, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            unlock.setText(R.string.editor_unlock);
            unlock.setIconResource(R.drawable.ic_lock_open);
            unlock.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    session.setLocked(e.id, false);
                }
            });
            notice.addView(unlock);
            root.addView(notice);
        }
        final int controlsStart = root.getChildCount();

        root.addView(textField(R.string.prop_name, e.name == null ? "" : e.name, false, new TextCommit() {
            @Override
            public void commit(String value) {
                session.rename(e.id, value);
            }
        }));

        // Transform
        header(R.string.prop_transform);
        LinearLayout r1 = row();
        r1.addView(numberField(R.string.prop_x, AnimatableProperty.X));
        r1.addView(numberField(R.string.prop_y, AnimatableProperty.Y));
        r1.addView(keyButton("position"));
        root.addView(r1);
        LinearLayout r2 = row();
        if (e.type == ElementType.CIRCLE) {
            r2.addView(numberField(R.string.prop_radius, AnimatableProperty.RADIUS));
        } else if (e.type == ElementType.SQUARE) {
            r2.addView(numberField(R.string.prop_width, AnimatableProperty.WIDTH));
        } else if (e.type == ElementType.LINE || e.type == ElementType.TEXT) {
            r2.addView(numberField(R.string.prop_width, AnimatableProperty.WIDTH));
        } else {
            r2.addView(numberField(R.string.prop_width, AnimatableProperty.WIDTH));
            r2.addView(numberField(R.string.prop_height, AnimatableProperty.HEIGHT));
        }
        root.addView(r2);
        LinearLayout r3 = row();
        r3.addView(numberField(R.string.prop_rotation, AnimatableProperty.ROTATION));
        r3.addView(keyButton(AnimatableProperty.ROTATION));
        r3.addView(numberField(R.string.prop_scale, AnimatableProperty.SCALE));
        r3.addView(keyButton(AnimatableProperty.SCALE));
        root.addView(r3);
        opacityRow();

        // Appearance
        header(R.string.prop_appearance);
        if (e.type == ElementType.TEXT) {
            colorRow(R.string.prop_text_color, "fill", false, AnimatableProperty.FILL);
        } else if (e.type == ElementType.LINE) {
            colorRow(R.string.prop_stroke, "stroke", false, AnimatableProperty.STROKE);
            LinearLayout w = row();
            w.addView(numberField(R.string.prop_stroke_width, AnimatableProperty.STROKE_WIDTH));
            root.addView(w);
        } else {
            colorRow(R.string.prop_fill, "fill", true, AnimatableProperty.FILL);
            colorRow(e.type == ElementType.TEXT ? R.string.prop_text_outline : R.string.prop_stroke, "stroke",
                    true, AnimatableProperty.STROKE);
            LinearLayout w = row();
            w.addView(numberField(R.string.prop_stroke_width, AnimatableProperty.STROKE_WIDTH));
            if (e.type == ElementType.ROUNDED_RECTANGLE) {
                w.addView(numberField(R.string.prop_corner_radius, "cornerRadius"));
            }
            root.addView(w);
        }
        if (e.type == ElementType.POLYGON || e.type == ElementType.STAR) {
            LinearLayout sides = row();
            sides.addView(numberField(e.type == ElementType.STAR ? R.string.prop_points : R.string.prop_sides, "sides"));
            if (e.type == ElementType.STAR) {
                sides.addView(numberField(R.string.prop_inner_ratio, "innerRatio"));
            }
            root.addView(sides);
        }
        if (e.type == ElementType.PATH) {
            root.addView(textField(R.string.prop_path_data, e.pathData == null ? "" : e.pathData, true,
                    new TextCommit() {
                        @Override
                        public void commit(final String value) {
                            final String problem = PathDataCheck.check(value, 20000);
                            if (problem != null) {
                                lastFieldError = context.getString(R.string.editor_path_invalid, problem);
                                return;
                            }
                            lastFieldError = null;
                            session.edit(e.id, new EditorSession.ElementEdit() {
                                @Override
                                public void apply(Element el) {
                                    el.pathData = value;
                                }
                            });
                        }
                    }));
        }
        if (e.type == ElementType.TEXT) {
            buildText(e);
        }

        // Timing
        header(R.string.prop_timing);
        LinearLayout t = row();
        t.addView(numberField(R.string.prop_clip_start, "start"));
        t.addView(numberField(R.string.prop_clip_duration, "clipDuration"));
        root.addView(t);

        header(R.string.prop_actions);
        LinearLayout actions = row();
        actions.addView(textButton(R.string.prop_duplicate, R.drawable.ic_copy, true, new Runnable() {
            @Override
            public void run() {
                session.duplicateSelected();
            }
        }));
        actions.addView(textButton(R.string.prop_delete, R.drawable.ic_delete, true, new Runnable() {
            @Override
            public void run() {
                session.deleteSelected();
            }
        }));
        root.addView(actions);

        if (e.locked) {
            for (int i = controlsStart; i < root.getChildCount(); i++) {
                setEnabledTree(root.getChildAt(i), false);
            }
        }
    }

    private void add(View v) {
        root.addView(v);
    }

    private void buildText(final Element e) {
        header(R.string.prop_text);
        root.addView(textField(R.string.prop_text_content, e.text == null ? "" : e.text, true, new TextCommit() {
            @Override
            public void commit(final String value) {
                if (value.length() == 0) {
                    lastFieldError = context.getString(R.string.prop_text_required);
                    return;
                }
                lastFieldError = null;
                session.edit(e.id, new EditorSession.ElementEdit() {
                    @Override
                    public void apply(Element el) {
                        el.text = value.length() > 2000 ? value.substring(0, 2000) : value;
                    }
                });
            }
        }));

        // Font family chips
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        final ChipGroup chips = new ChipGroup(context);
        chips.setSingleSelection(true);
        chips.setSingleLine(true);
        chips.setSelectionRequired(true);
        final List<String> families = FontFamilies.ALL;
        for (int i = 0; i < families.size(); i++) {
            Chip chip = new Chip(context, null, com.google.android.material.R.attr.chipStyle);
            chip.setId(View.generateViewId());
            chip.setCheckable(true);
            chip.setText(fontLabel(families.get(i)));
            chip.setTypeface(Typeface.create(families.get(i), Typeface.NORMAL));
            chip.setTag(families.get(i));
            chips.addView(chip);
        }
        chips.setOnCheckedStateChangeListener(new ChipGroup.OnCheckedStateChangeListener() {
            @Override
            public void onCheckedChanged(ChipGroup group, List<Integer> checkedIds) {
                if (checkedIds.isEmpty()) {
                    return;
                }
                Chip c = (Chip) group.findViewById(checkedIds.get(0));
                final String family = (String) c.getTag();
                if (!family.equals(e.fontFamily)) {
                    session.edit(e.id, new EditorSession.ElementEdit() {
                        @Override
                        public void apply(Element el) {
                            el.fontFamily = family;
                        }
                    });
                }
            }
        });
        scroll.addView(chips);
        root.addView(labeled(R.string.prop_font, scroll));
        refreshers.add(new Refresher() {
            @Override
            public void refresh(Element el, ElementState s) {
                if (el == null) {
                    return;
                }
                for (int i = 0; i < chips.getChildCount(); i++) {
                    Chip c = (Chip) chips.getChildAt(i);
                    boolean on = el.fontFamily.equals(c.getTag());
                    if (c.isChecked() != on) {
                        c.setChecked(on);
                    }
                }
            }
        });

        LinearLayout sizes = row();
        sizes.addView(numberField(R.string.prop_font_size, "fontSize"));
        sizes.addView(numberField(R.string.prop_letter_spacing, "letterSpacing"));
        sizes.addView(numberField(R.string.prop_line_spacing, "lineSpacing"));
        root.addView(sizes);

        // Bold / italic and alignment
        LinearLayout styleRow = row();
        styleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final MaterialButtonToggleGroup style = new MaterialButtonToggleGroup(context);
        style.setSingleSelection(false);
        final MaterialButton bold = iconToggle(R.drawable.ic_bold, R.string.prop_bold);
        final MaterialButton italic = iconToggle(R.drawable.ic_italic, R.string.prop_italic);
        style.addView(bold);
        style.addView(italic);
        style.addOnButtonCheckedListener(new MaterialButtonToggleGroup.OnButtonCheckedListener() {
            @Override
            public void onButtonChecked(MaterialButtonToggleGroup g, final int id, final boolean checked) {
                final boolean isBold = id == bold.getId();
                if ((isBold ? e.bold : e.italic) == checked) {
                    return;
                }
                session.edit(e.id, new EditorSession.ElementEdit() {
                    @Override
                    public void apply(Element el) {
                        if (isBold) {
                            el.bold = checked;
                        } else {
                            el.italic = checked;
                        }
                    }
                });
            }
        });
        styleRow.addView(style);
        final MaterialButtonToggleGroup align = new MaterialButtonToggleGroup(context);
        align.setSingleSelection(true);
        align.setSelectionRequired(true);
        final MaterialButton left = iconToggle(R.drawable.ic_align_left, R.string.prop_align_left);
        final MaterialButton center = iconToggle(R.drawable.ic_align_center, R.string.prop_align_center);
        final MaterialButton right = iconToggle(R.drawable.ic_align_right, R.string.prop_align_right);
        align.addView(left);
        align.addView(center);
        align.addView(right);
        align.addOnButtonCheckedListener(new MaterialButtonToggleGroup.OnButtonCheckedListener() {
            @Override
            public void onButtonChecked(MaterialButtonToggleGroup g, int id, boolean checked) {
                if (!checked) {
                    return;
                }
                final String value = id == left.getId() ? "left" : (id == right.getId() ? "right" : "center");
                if (!value.equals(e.align)) {
                    session.edit(e.id, new EditorSession.ElementEdit() {
                        @Override
                        public void apply(Element el) {
                            el.align = value;
                        }
                    });
                }
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart((int) (16 * density));
        styleRow.addView(align, lp);
        root.addView(styleRow);
        refreshers.add(new Refresher() {
            @Override
            public void refresh(Element el, ElementState s) {
                if (el == null) {
                    return;
                }
                if (bold.isChecked() != el.bold) {
                    bold.setChecked(el.bold);
                }
                if (italic.isChecked() != el.italic) {
                    italic.setChecked(el.italic);
                }
                MaterialButton want = "left".equals(el.align) ? left : ("right".equals(el.align) ? right : center);
                if (!want.isChecked()) {
                    align.check(want.getId());
                }
            }
        });

        colorRow(R.string.prop_text_outline, "stroke", true, AnimatableProperty.STROKE);
        LinearLayout ow = row();
        ow.addView(numberField(R.string.prop_stroke_width, AnimatableProperty.STROKE_WIDTH));
        root.addView(ow);
        colorRow(R.string.prop_text_background, "textBg", true, null);
    }

    private MaterialButton iconToggle(int icon, int description) {
        MaterialButton b = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialIconButtonOutlinedStyle);
        b.setId(View.generateViewId());
        b.setCheckable(true);
        b.setIconResource(icon);
        b.setContentDescription(context.getString(description));
        return b;
    }

    private String fontLabel(String family) {
        if ("sans-serif-condensed".equals(family)) {
            return context.getString(R.string.font_sans_serif_condensed);
        }
        if ("serif".equals(family)) {
            return context.getString(R.string.font_serif);
        }
        if ("monospace".equals(family)) {
            return context.getString(R.string.font_monospace);
        }
        if ("cursive".equals(family)) {
            return context.getString(R.string.font_cursive);
        }
        if ("casual".equals(family)) {
            return context.getString(R.string.font_casual);
        }
        return context.getString(R.string.font_sans_serif);
    }

    // ------------------------------------------------------------------ numbers

    private static boolean isAnimatable(String key) {
        return AnimatableProperty.NUMERIC.contains(key);
    }

    private double read(Element e, ElementState s, String key) {
        if (key.equals("sceneDuration")) {
            return session.currentScene().duration;
        }
        if (isAnimatable(key)) {
            if (AnimatableProperty.X.equals(key)) {
                return s.x;
            }
            if (AnimatableProperty.Y.equals(key)) {
                return s.y;
            }
            if (AnimatableProperty.SCALE.equals(key)) {
                return s.scale;
            }
            if (AnimatableProperty.ROTATION.equals(key)) {
                return s.rotation;
            }
            if (AnimatableProperty.OPACITY.equals(key)) {
                return s.opacity;
            }
            if (AnimatableProperty.WIDTH.equals(key)) {
                return s.width;
            }
            if (AnimatableProperty.HEIGHT.equals(key)) {
                return s.height;
            }
            if (AnimatableProperty.RADIUS.equals(key)) {
                return s.radius;
            }
            return s.strokeWidth;
        }
        if (key.equals("start")) {
            return e.start;
        }
        if (key.equals("clipDuration")) {
            double len = e.clipDuration < 0 ? session.currentScene().duration - e.start : e.clipDuration;
            return Math.max(0, len);
        }
        if (key.equals("fontSize")) {
            return e.fontSize;
        }
        if (key.equals("cornerRadius")) {
            return e.cornerRadius;
        }
        if (key.equals("innerRatio")) {
            return e.innerRatio;
        }
        if (key.equals("sides")) {
            return e.sides;
        }
        if (key.equals("letterSpacing")) {
            return e.letterSpacing;
        }
        return e.lineSpacing;
    }

    private void write(final String key, final double v) {
        if (key.equals("sceneDuration")) {
            session.setSceneDuration(v);
            return;
        }
        Element e = session.selected();
        if (e == null) {
            return;
        }
        if (isAnimatable(key)) {
            session.setNumber(e.id, key, v);
        } else if (key.equals("start")) {
            session.setClip(e.id, v, e.clipDuration < 0 ? null : Double.valueOf(e.clipDuration));
        } else if (key.equals("clipDuration")) {
            session.setClip(e.id, e.start, Double.valueOf(v));
        } else {
            session.edit(e.id, new EditorSession.ElementEdit() {
                @Override
                public void apply(Element el) {
                    if (key.equals("fontSize")) {
                        el.fontSize = Math.max(1, Math.min(1000, v));
                    } else if (key.equals("cornerRadius")) {
                        el.cornerRadius = Math.max(0, v);
                    } else if (key.equals("innerRatio")) {
                        el.innerRatio = Math.max(0.05, Math.min(0.95, v));
                    } else if (key.equals("sides")) {
                        el.sides = (int) Math.max(3, Math.min(64, Math.round(v)));
                    } else if (key.equals("letterSpacing")) {
                        el.letterSpacing = Math.max(-1, Math.min(5, v));
                    } else if (key.equals("lineSpacing")) {
                        el.lineSpacing = Math.max(0.3, Math.min(5, v));
                    }
                }
            });
        }
    }

    private static String format(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) {
            return String.valueOf((long) Math.rint(v));
        }
        return String.format(Locale.US, "%.2f", v);
    }

    private View numberField(int label, final String key) {
        final TextInputLayout layout = (TextInputLayout) inflater.inflate(R.layout.view_number_field, null, false);
        layout.setHint(context.getString(label));
        final TextInputEditText edit = (TextInputEditText) layout.findViewById(R.id.edit);
        final Runnable commit = new Runnable() {
            @Override
            public void run() {
                String raw = edit.getText() == null ? "" : edit.getText().toString().trim();
                double v;
                try {
                    v = Double.parseDouble(raw);
                } catch (NumberFormatException ex) {
                    layout.setError(context.getString(R.string.editor_invalid_number));
                    return;
                }
                if (Double.isNaN(v) || Double.isInfinite(v)) {
                    layout.setError(context.getString(R.string.editor_invalid_number));
                    return;
                }
                layout.setError(null);
                write(key, v);
                Element e = session.selected();
                edit.setText(format(read(e, e == null ? null : session.stateOf(e), key)));
            }
        };
        edit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    commit.run();
                    edit.clearFocus();
                    return false;
                }
                return false;
            }
        });
        edit.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) {
                    commit.run();
                }
            }
        });
        refreshers.add(new Refresher() {
            @Override
            public void refresh(Element e, ElementState s) {
                if (edit.hasFocus()) {
                    return;
                }
                if (e == null && !key.equals("sceneDuration")) {
                    return;
                }
                setIfChanged(edit, format(read(e, s, key)));
                layout.setError(null);
            }
        });
        return layout;
    }

    private static void setIfChanged(TextView v, String value) {
        if (!value.contentEquals(v.getText())) {
            v.setText(value);
        }
    }

    // ------------------------------------------------------------------ text fields

    private interface TextCommit {
        void commit(String value);
    }

    private String lastFieldError;

    private View textField(int label, String initial, boolean multiline, final TextCommit commit) {
        final TextInputLayout layout = new TextInputLayout(context, null,
                com.google.android.material.R.attr.textInputOutlinedDenseStyle);
        layout.setHint(context.getString(label));
        final TextInputEditText edit = new TextInputEditText(layout.getContext());
        edit.setText(initial);
        if (multiline) {
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            edit.setMaxLines(6);
        } else {
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
            edit.setSingleLine(true);
        }
        layout.addView(edit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        final boolean live = multiline;
        edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (live && edit.hasFocus()) {
                    lastFieldError = null;
                    commit.commit(s.toString());
                    layout.setError(lastFieldError);
                }
            }
        });
        edit.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (live) {
                    // One undo step for a whole typing session.
                    if (hasFocus) {
                        session.beginGesture();
                    } else {
                        session.endGesture();
                    }
                } else if (!hasFocus) {
                    commit.commit(edit.getText() == null ? "" : edit.getText().toString());
                }
            }
        });
        edit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    edit.clearFocus();
                }
                return false;
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (8 * density);
        layout.setLayoutParams(lp);
        return layout;
    }

    // ------------------------------------------------------------------ opacity and keyframes

    private void opacityRow() {
        LinearLayout row = row();
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView label = new TextView(context);
        label.setTextAppearance(R.style.TextAppearance_Motion_Label);
        label.setText(R.string.prop_opacity);
        row.addView(label);
        final Slider slider = new Slider(context);
        slider.setValueFrom(0f);
        slider.setValueTo(1f);
        slider.setContentDescription(context.getString(R.string.prop_opacity));
        row.addView(slider, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(Slider s) {
                session.beginGesture();
            }

            @Override
            public void onStopTrackingTouch(Slider s) {
                session.endGesture();
            }
        });
        slider.addOnChangeListener(new Slider.OnChangeListener() {
            @Override
            public void onValueChange(Slider s, float value, boolean fromUser) {
                Element e = session.selected();
                if (fromUser && e != null) {
                    session.setNumber(e.id, AnimatableProperty.OPACITY, value);
                }
            }
        });
        refreshers.add(new Refresher() {
            @Override
            public void refresh(Element e, ElementState s) {
                if (s == null) {
                    return;
                }
                float v = (float) Math.max(0, Math.min(1, s.opacity));
                if (Math.abs(slider.getValue() - v) > 0.001f) {
                    slider.setValue(v);
                }
            }
        });
        row.addView(keyButton(AnimatableProperty.OPACITY));
        root.addView(row);
    }

    private View keyButton(final String group) {
        final ImageButton b = new ImageButton(context, null,
                com.google.android.material.R.attr.materialIconButtonStyle);
        int size = (int) (40 * density);
        b.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Element e = session.selected();
                if (e == null) {
                    return;
                }
                if (session.hasKeyAtPlayhead(e, group)) {
                    session.removeKeyframe(e.id, group);
                } else {
                    session.addKeyframe(e.id, group);
                }
            }
        });
        refreshers.add(new Refresher() {
            @Override
            public void refresh(Element e, ElementState s) {
                if (e == null) {
                    return;
                }
                boolean has = session.hasKeyAtPlayhead(e, group);
                b.setImageResource(has ? R.drawable.ic_keyframe : R.drawable.ic_keyframe_outline);
                b.setContentDescription(context.getString(has ? R.string.prop_keyframe_remove
                        : R.string.prop_keyframe_add));
            }
        });
        return b;
    }

    // ------------------------------------------------------------------ colors

    private void colorRow(int label, final String kind, final boolean allowNone, String keyGroup) {
        LinearLayout head = row();
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = new TextView(context);
        title.setTextAppearance(R.style.TextAppearance_Motion_Label);
        title.setText(label);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (keyGroup != null) {
            head.addView(keyButton(keyGroup));
        }
        add(head);

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = new LinearLayout(context);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final List<View> swatchViews = new ArrayList<View>();
        final List<Integer> swatchColors = new ArrayList<Integer>();
        if (allowNone) {
            ImageView none = new ImageView(context);
            none.setImageResource(R.drawable.ic_close);
            none.setScaleType(ImageView.ScaleType.CENTER);
            none.setContentDescription(context.getString(R.string.prop_background_none));
            none.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyNone(kind);
                }
            });
            strip.addView(none, swatchParams());
            swatchViews.add(none);
            swatchColors.add(0);
        }
        for (final int color : swatches) {
            View sw = new View(context);
            sw.setContentDescription(Colors.toHex(color));
            sw.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyColor(kind, color);
                }
            });
            strip.addView(sw, swatchParams());
            swatchViews.add(sw);
            swatchColors.add(color);
        }
        scroll.addView(strip);
        add(scroll);

        final TextInputLayout hexLayout = new TextInputLayout(context, null,
                com.google.android.material.R.attr.textInputOutlinedDenseStyle);
        hexLayout.setHint(context.getString(R.string.prop_custom_color));
        final TextInputEditText hex = new TextInputEditText(hexLayout.getContext());
        hex.setSingleLine(true);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setImeOptions(EditorInfo.IME_ACTION_DONE);
        hexLayout.addView(hex, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        final Runnable commitHex = new Runnable() {
            @Override
            public void run() {
                String raw = hex.getText() == null ? "" : hex.getText().toString().trim();
                if (raw.length() == 0) {
                    return;
                }
                try {
                    applyColor(kind, Colors.parse(raw.startsWith("#") ? raw : "#" + raw));
                    hexLayout.setError(null);
                } catch (IllegalArgumentException ex) {
                    hexLayout.setError(context.getString(R.string.editor_invalid_color));
                }
            }
        };
        hex.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    commitHex.run();
                    hex.clearFocus();
                }
                return false;
            }
        });
        hex.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) {
                    commitHex.run();
                }
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (160 * density),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (4 * density);
        hexLayout.setLayoutParams(lp);
        add(hexLayout);

        refreshers.add(new Refresher() {
            @Override
            public void refresh(Element e, ElementState s) {
                boolean enabled = currentEnabled(kind, e);
                int color = currentColor(kind, e, s);
                for (int i = 0; i < swatchViews.size(); i++) {
                    int c = swatchColors.get(i);
                    boolean none = allowNone && i == 0;
                    boolean selected = none ? !enabled : (enabled && c == color);
                    styleSwatch(swatchViews.get(i), none, c, selected);
                }
                if (enabled && !hex.hasFocus()) {
                    setIfChanged(hex, Colors.toHex(color));
                }
            }
        });
    }

    private LinearLayout.LayoutParams swatchParams() {
        int size = (int) (context.getResources().getDimension(R.dimen.swatch_size));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.setMargins((int) (3 * density), (int) (4 * density), (int) (3 * density), (int) (4 * density));
        return lp;
    }

    private void styleSwatch(View v, boolean none, int color, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(none ? MaterialColors.getColor(v, com.google.android.material.R.attr.colorSurface) : color);
        int ring = MaterialColors.getColor(v, selected ? androidx.appcompat.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOutlineVariant);
        d.setStroke((int) ((selected ? 3 : 1) * density), ring);
        v.setBackground(d);
    }

    private boolean currentEnabled(String kind, Element e) {
        if (e == null) {
            return true;
        }
        if (kind.equals("fill")) {
            return e.hasFill;
        }
        if (kind.equals("stroke")) {
            return e.hasStroke;
        }
        if (kind.equals("textBg")) {
            return e.hasBackground;
        }
        return true;
    }

    private int currentColor(String kind, Element e, ElementState s) {
        if (kind.equals("scene")) {
            return session.currentScene().background;
        }
        if (e == null || s == null) {
            return 0xFF000000;
        }
        if (kind.equals("fill")) {
            return s.fill;
        }
        if (kind.equals("stroke")) {
            return s.stroke;
        }
        return e.background;
    }

    private void applyColor(String kind, final int color) {
        if (kind.equals("scene")) {
            session.setSceneBackground(color);
            return;
        }
        Element e = session.selected();
        if (e == null) {
            return;
        }
        if (kind.equals("fill")) {
            session.setColor(e.id, AnimatableProperty.FILL, color);
        } else if (kind.equals("stroke")) {
            session.setColor(e.id, AnimatableProperty.STROKE, color);
        } else {
            session.edit(e.id, new EditorSession.ElementEdit() {
                @Override
                public void apply(Element el) {
                    el.hasBackground = true;
                    el.background = color;
                }
            });
        }
    }

    private void applyNone(final String kind) {
        Element e = session.selected();
        if (e == null) {
            return;
        }
        session.edit(e.id, new EditorSession.ElementEdit() {
            @Override
            public void apply(Element el) {
                if (kind.equals("fill")) {
                    el.hasFill = false;
                } else if (kind.equals("stroke")) {
                    el.hasStroke = false;
                } else {
                    el.hasBackground = false;
                }
            }
        });
    }

    // ------------------------------------------------------------------ small builders

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(context);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutParams(topMargin(8));
        return r;
    }

    private LinearLayout.LayoutParams topMargin(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (dp * density);
        return lp;
    }

    private void header(int title) {
        TextView t = new TextView(context);
        t.setTextAppearance(R.style.TextAppearance_Motion_Overline);
        t.setText(title);
        LinearLayout.LayoutParams lp = topMargin(20);
        add(t);
        t.setLayoutParams(lp);
    }

    private View labeled(int label, View content) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutParams(topMargin(8));
        TextView t = new TextView(context);
        t.setTextAppearance(R.style.TextAppearance_Motion_Label);
        t.setText(label);
        box.addView(t);
        box.addView(content);
        return box;
    }

    private View textButton(int text, int icon, boolean enabled, final Runnable action) {
        MaterialButton b = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(text);
        b.setIconResource(icon);
        b.setEnabled(enabled);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd((int) (8 * density));
        b.setLayoutParams(lp);
        return b;
    }

    private static void setEnabledTree(View v, boolean enabled) {
        v.setEnabled(enabled);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                setEnabledTree(g.getChildAt(i), enabled);
            }
        }
    }
}
