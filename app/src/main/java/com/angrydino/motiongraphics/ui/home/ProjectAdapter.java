package com.angrydino.motiongraphics.ui.home;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.data.ProjectSummary;
import com.angrydino.motiongraphics.engine.Timeline;
import com.angrydino.motiongraphics.ui.common.Format;
import com.angrydino.motiongraphics.ui.common.ProjectThumbnailView;

import java.util.ArrayList;
import java.util.List;

/** Dashboard list: header (hero + quick actions), then projects, or an empty state. */
final class ProjectAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    interface Callbacks {
        void onOpen(ProjectSummary p);

        void onMore(ProjectSummary p, View anchor);

        void onQuickAction(int id);
    }

    static final int ACTION_AI = 1;
    static final int ACTION_TEMPLATES = 2;
    static final int ACTION_ASSETS = 3;
    static final int ACTION_IMPORT = 4;
    static final int ACTION_HISTORY = 5;
    static final int ACTION_SETTINGS = 6;

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_PROJECT = 1;
    private static final int TYPE_EMPTY = 2;

    private final Callbacks callbacks;
    private final List<ProjectSummary> items = new ArrayList<ProjectSummary>();

    ProjectAdapter(Callbacks callbacks) {
        this.callbacks = callbacks;
    }

    void setItems(List<ProjectSummary> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        if (position == 0) {
            return TYPE_HEADER;
        }
        return items.isEmpty() ? TYPE_EMPTY : TYPE_PROJECT;
    }

    @Override
    public int getItemCount() {
        return 1 + (items.isEmpty() ? 1 : items.size());
    }

    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(inf.inflate(R.layout.item_home_header, parent, false), inf, callbacks);
        }
        if (viewType == TYPE_EMPTY) {
            return new RecyclerView.ViewHolder(inf.inflate(R.layout.item_empty_projects, parent, false)) {
            };
        }
        return new ProjectHolder(inf.inflate(R.layout.item_project, parent, false));
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof ProjectHolder) {
            ((ProjectHolder) holder).bind(items.get(position - 1), callbacks);
        }
    }

    private static final class HeaderHolder extends RecyclerView.ViewHolder {
        HeaderHolder(View v, LayoutInflater inf, final Callbacks callbacks) {
            super(v);
            GridLayout grid = (GridLayout) v.findViewById(R.id.quick_grid);
            addAction(inf, grid, R.drawable.ic_ai_sparkle, R.string.action_ai_generator, ACTION_AI, callbacks);
            addAction(inf, grid, R.drawable.ic_templates, R.string.action_templates, ACTION_TEMPLATES, callbacks);
            addAction(inf, grid, R.drawable.ic_folder, R.string.action_assets, ACTION_ASSETS, callbacks);
            addAction(inf, grid, R.drawable.ic_import, R.string.action_import, ACTION_IMPORT, callbacks);
            addAction(inf, grid, R.drawable.ic_history, R.string.action_export_history, ACTION_HISTORY, callbacks);
            addAction(inf, grid, R.drawable.ic_settings, R.string.action_settings, ACTION_SETTINGS, callbacks);
            v.findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    callbacks.onQuickAction(ACTION_SETTINGS);
                }
            });
        }

        private static void addAction(LayoutInflater inf, GridLayout grid, int icon, int label,
                                      final int id, final Callbacks callbacks) {
            View card = inf.inflate(R.layout.item_quick_action, grid, false);
            ((ImageView) card.findViewById(R.id.icon)).setImageResource(icon);
            ((TextView) card.findViewById(R.id.label)).setText(label);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    callbacks.onQuickAction(id);
                }
            });
            grid.addView(card);
        }
    }

    private static final class ProjectHolder extends RecyclerView.ViewHolder {
        private final View card;
        private final ProjectThumbnailView thumb;
        private final TextView name;
        private final TextView meta;
        private final TextView modified;
        private final View more;

        ProjectHolder(View v) {
            super(v);
            card = v.findViewById(R.id.card);
            thumb = (ProjectThumbnailView) v.findViewById(R.id.thumb);
            name = (TextView) v.findViewById(R.id.name);
            meta = (TextView) v.findViewById(R.id.meta);
            modified = (TextView) v.findViewById(R.id.modified);
            more = v.findViewById(R.id.more);
        }

        void bind(final ProjectSummary p, final Callbacks callbacks) {
            Context c = itemView.getContext();
            thumb.setProject(p.project);
            name.setText(p.name);
            String scenes = p.sceneCount == 1 ? c.getString(R.string.project_scene_count_one)
                    : c.getString(R.string.project_scene_count, p.sceneCount);
            meta.setText(c.getString(R.string.project_meta, Timeline.formatDuration(p.durationSeconds),
                    p.width + "×" + p.height, scenes));
            modified.setText(c.getString(R.string.project_modified, Format.relativeTime(c, p.modifiedAt)));
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    callbacks.onOpen(p);
                }
            });
            more.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    callbacks.onMore(p, v);
                }
            });
        }
    }
}
