package com.angrydino.motiongraphics.ui.history;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.angrydino.motiongraphics.MotionApp;
import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.data.ExportHistory;
import com.angrydino.motiongraphics.ui.common.Format;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;

/** Shows every export attempt, newest first. */
public class ExportHistoryActivity extends AppCompatActivity {

    private final List<ExportHistory.Entry> entries = new ArrayList<ExportHistory.Entry>();
    private ExportHistory history;
    private RecyclerView list;
    private View empty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list_screen);
        history = ((MotionApp) getApplication()).getHistory();
        MaterialToolbar toolbar = (MaterialToolbar) findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.history_title);
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        Menu menu = toolbar.getMenu();
        MenuItem clear = menu.add(0, 1, 0, R.string.history_clear);
        clear.setIcon(R.drawable.ic_delete);
        clear.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.setOnMenuItemClickListener(new MaterialToolbar.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                history.clear();
                reload();
                return true;
            }
        });
        list = (RecyclerView) findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(new Adapter());
        empty = findViewById(R.id.empty);
        ((ImageView) findViewById(R.id.empty_icon)).setImageResource(R.drawable.ic_history);
        ((TextView) findViewById(R.id.empty_title)).setText(R.string.history_empty_title);
        ((TextView) findViewById(R.id.empty_body)).setText(R.string.history_empty_body);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        entries.clear();
        entries.addAll(history.list());
        list.getAdapter().notifyDataSetChanged();
        empty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private final class Adapter extends RecyclerView.Adapter<Adapter.Holder> {
        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_history, parent, false));
        }

        @Override
        public void onBindViewHolder(Holder h, int position) {
            ExportHistory.Entry e = entries.get(position);
            h.title.setText(e.projectName);
            String kind = getString(R.string.history_kind_project);
            String when = Format.relativeTime(ExportHistoryActivity.this, e.time);
            h.subtitle.setText(e.success ? kind + " · " + e.fileName + " · " + when
                    : getString(R.string.history_failed) + " · " + e.detail + " · " + when);
            h.icon.setImageResource(e.success ? R.drawable.ic_check : R.drawable.ic_error);
            int attr = e.success ? com.google.android.material.R.attr.colorPrimary
                    : com.google.android.material.R.attr.colorError;
            h.icon.setColorFilter(com.google.android.material.color.MaterialColors.getColor(h.icon, attr));
        }

        @Override
        public int getItemCount() {
            return entries.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView title;
            final TextView subtitle;

            Holder(View v) {
                super(v);
                icon = (ImageView) v.findViewById(R.id.icon);
                title = (TextView) v.findViewById(R.id.title);
                subtitle = (TextView) v.findViewById(R.id.subtitle);
            }
        }
    }
}
