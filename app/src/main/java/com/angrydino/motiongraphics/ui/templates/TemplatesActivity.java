package com.angrydino.motiongraphics.ui.templates;

import android.content.res.AssetManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.angrydino.motiongraphics.MotionApp;
import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.data.ProjectRepository;
import com.angrydino.motiongraphics.data.StorageException;
import com.angrydino.motiongraphics.engine.Timeline;
import com.angrydino.motiongraphics.model.Project;
import com.angrydino.motiongraphics.schema.ParseResult;
import com.angrydino.motiongraphics.schema.ProjectJson;
import com.angrydino.motiongraphics.ui.common.Messages;
import com.angrydino.motiongraphics.ui.common.ProjectThumbnailView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Lists the bundled templates (validated JSON in assets/templates) and copies one into a project. */
public class TemplatesActivity extends AppCompatActivity {

    private static final String DIR = "templates";

    private static final class Template {
        String json;
        String description;
        Project project;
    }

    private final List<Template> templates = new ArrayList<Template>();
    private RecyclerView list;
    private View empty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list_screen);
        MaterialToolbar toolbar = (MaterialToolbar) findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.templates_title);
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        list = (RecyclerView) findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        empty = findViewById(R.id.empty);

        String problem = loadTemplates();
        if (problem != null) {
            showEmpty(problem);
        }
        list.setAdapter(new Adapter());
    }

    private void showEmpty(String message) {
        empty.setVisibility(View.VISIBLE);
        ((android.widget.ImageView) findViewById(R.id.empty_icon)).setImageResource(R.drawable.ic_error);
        ((TextView) findViewById(R.id.empty_title)).setText(R.string.templates_title);
        ((TextView) findViewById(R.id.empty_body)).setText(getString(R.string.templates_load_failed, message));
    }

    /** Returns null on success, otherwise a message for the user. */
    private String loadTemplates() {
        AssetManager am = getAssets();
        String[] names;
        try {
            names = am.list(DIR);
        } catch (IOException e) {
            return e.getMessage();
        }
        if (names == null) {
            return "no templates found";
        }
        StringBuilder bad = new StringBuilder();
        for (String n : names) {
            if (!n.endsWith(".json")) {
                continue;
            }
            try {
                String json = readAsset(am, DIR + "/" + n);
                ParseResult r = ProjectJson.parse(json);
                if (!r.isValid()) {
                    bad.append(n).append(": ").append(r.describeErrors(2)).append('\n');
                    continue;
                }
                Template t = new Template();
                t.json = json;
                t.project = r.getProject();
                t.description = new JSONObject(json).optJSONObject("meta") == null ? ""
                        : new JSONObject(json).optJSONObject("meta").optString("description", "");
                templates.add(t);
            } catch (IOException e) {
                bad.append(n).append(": ").append(e.getMessage()).append('\n');
            } catch (JSONException e) {
                bad.append(n).append(": ").append(e.getMessage()).append('\n');
            }
        }
        return templates.isEmpty() ? (bad.length() == 0 ? "no templates found" : bad.toString().trim()) : null;
    }

    private static String readAsset(AssetManager am, String path) throws IOException {
        InputStream in = am.open(path);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

    private void useTemplate(final Template t) {
        final MotionApp app = (MotionApp) getApplication();
        final View anchor = list;
        app.getIo().execute(new Runnable() {
            @Override
            public void run() {
                String message;
                try {
                    Project p = app.getRepository().importJson(t.json, t.project.name);
                    message = getString(R.string.templates_created, p.name);
                } catch (ProjectRepository.ImportException e) {
                    message = getString(R.string.error_generic, e.getMessage());
                } catch (StorageException e) {
                    message = getString(R.string.error_generic, e.getMessage());
                }
                final String m = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()) {
                            Messages.show(anchor, m);
                        }
                    }
                });
            }
        });
    }

    private final class Adapter extends RecyclerView.Adapter<Adapter.Holder> {
        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_template, parent, false));
        }

        @Override
        public void onBindViewHolder(Holder h, int position) {
            final Template t = templates.get(position);
            h.thumb.setProject(t.project);
            h.name.setText(t.project.name);
            h.desc.setText(t.description);
            h.meta.setText(getString(R.string.project_meta, Timeline.formatDuration(t.project.durationSeconds()),
                    t.project.settings.width + "×" + t.project.settings.height, t.project.settings.aspectLabel()));
            h.use.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    useTemplate(t);
                }
            });
        }

        @Override
        public int getItemCount() {
            return templates.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final ProjectThumbnailView thumb;
            final TextView name;
            final TextView desc;
            final TextView meta;
            final MaterialButton use;

            Holder(View v) {
                super(v);
                thumb = (ProjectThumbnailView) v.findViewById(R.id.thumb);
                name = (TextView) v.findViewById(R.id.name);
                desc = (TextView) v.findViewById(R.id.desc);
                meta = (TextView) v.findViewById(R.id.meta);
                use = (MaterialButton) v.findViewById(R.id.use);
            }
        }
    }
}
