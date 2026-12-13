package com.angrydino.motiongraphics.ui.editor;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.angrydino.motiongraphics.R;
import com.angrydino.motiongraphics.editor.EditorSession;
import com.angrydino.motiongraphics.model.Element;
import com.angrydino.motiongraphics.model.ElementType;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

/**
 * Layer list for the current scene, top layer first. Each row shows visibility, lock and a menu
 * (rename, duplicate, delete, move). Rows reorder by dragging the handle.
 */
public final class LayersPanel implements EditorSession.Listener {

    public interface RenameRequest {
        void onRenameRequested(Element element);
    }

    private final EditorSession session;
    private final RenameRequest renameRequest;
    private final RecyclerView list;
    private final View emptyView;
    private final Adapter adapter = new Adapter();
    private final ItemTouchHelper touchHelper;

    /** Snapshot in display order (top layer first); the live list is session data. */
    private final List<Element> rows = new ArrayList<Element>();
    private int dragFrom = -1;
    private int dragTo = -1;

    public LayersPanel(Context context, RecyclerView list, View emptyView, EditorSession session,
                       RenameRequest renameRequest) {
        this.session = session;
        this.list = list;
        this.emptyView = emptyView;
        this.renameRequest = renameRequest;
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setAdapter(adapter);
        touchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(RecyclerView rv, RecyclerView.ViewHolder from, RecyclerView.ViewHolder to) {
                int a = from.getBindingAdapterPosition();
                int b = to.getBindingAdapterPosition();
                if (a < 0 || b < 0) {
                    return false;
                }
                if (dragFrom < 0) {
                    dragFrom = a;
                }
                dragTo = b;
                Element moved = rows.remove(a);
                rows.add(b, moved);
                adapter.notifyItemMoved(a, b);
                return true;
            }

            @Override
            public void onSwiped(RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return false;
            }

            @Override
            public void clearView(RecyclerView rv, RecyclerView.ViewHolder vh) {
                super.clearView(rv, vh);
                if (dragFrom >= 0 && dragTo >= 0 && dragFrom != dragTo) {
                    int size = rows.size();
                    // Display index 0 is the top layer, which is the last index in the scene list.
                    session.moveLayer(size - 1 - dragFrom, size - 1 - dragTo);
                }
                dragFrom = -1;
                dragTo = -1;
            }
        });
        touchHelper.attachToRecyclerView(list);
        session.addListener(this);
        reload();
    }

    private void reload() {
        rows.clear();
        List<Element> els = session.currentScene().elements;
        for (int i = els.size() - 1; i >= 0; i--) {
            rows.add(els.get(i));
        }
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDocumentChanged() {
        if (dragFrom < 0) {
            reload();
        }
    }

    @Override
    public void onSelectionChanged() {
        if (dragFrom < 0) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    public void onPlayheadChanged() {
        // The list only depends on the scene; reload when playback crosses into another scene.
        if (dragFrom < 0 && !sameScene()) {
            reload();
        }
    }

    private boolean sameScene() {
        List<Element> els = session.currentScene().elements;
        if (els.size() != rows.size()) {
            return false;
        }
        for (int i = 0; i < els.size(); i++) {
            if (els.get(els.size() - 1 - i) != rows.get(i)) {
                return false;
            }
        }
        return true;
    }

    static int iconFor(ElementType t) {
        switch (t) {
            case CIRCLE:
                return R.drawable.ic_shape_circle;
            case RECTANGLE:
                return R.drawable.ic_shape_rectangle;
            case ROUNDED_RECTANGLE:
                return R.drawable.ic_shape_rounded;
            case SQUARE:
                return R.drawable.ic_shape_square;
            case ELLIPSE:
                return R.drawable.ic_shape_ellipse;
            case LINE:
                return R.drawable.ic_shape_line;
            case POLYGON:
                return R.drawable.ic_shape_polygon;
            case STAR:
                return R.drawable.ic_shape_star;
            case ARROW:
                return R.drawable.ic_shape_arrow;
            case PATH:
                return R.drawable.ic_shape_path;
            default:
                return R.drawable.ic_text;
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Adapter.Holder> {
        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_layer, parent, false));
        }

        @Override
        public void onBindViewHolder(final Holder h, int position) {
            final Element e = rows.get(position);
            Context c = h.itemView.getContext();
            boolean selected = e.id.equals(session.getSelectedId());
            h.card.setCardBackgroundColor(MaterialColors.getColor(h.card, selected
                    ? com.google.android.material.R.attr.colorSecondaryContainer
                    : com.google.android.material.R.attr.colorSurfaceContainer));
            h.typeIcon.setImageResource(iconFor(e.type));
            h.name.setText(e.name != null ? e.name : e.id);
            h.name.setAlpha(e.visible ? 1f : 0.5f);
            h.visible.setImageResource(e.visible ? R.drawable.ic_visibility : R.drawable.ic_visibility_off);
            h.visible.setContentDescription(c.getString(e.visible ? R.string.layer_hide : R.string.layer_show));
            h.lock.setImageResource(e.locked ? R.drawable.ic_lock : R.drawable.ic_lock_open);
            h.lock.setContentDescription(c.getString(e.locked ? R.string.layer_unlock : R.string.layer_lock));
            h.card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    session.select(e.id);
                }
            });
            h.visible.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    session.setVisible(e.id, !e.visible);
                }
            });
            h.lock.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    session.setLocked(e.id, !e.locked);
                }
            });
            h.more.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showMenu(v, e);
                }
            });
            h.handle.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        touchHelper.startDrag(h);
                    }
                    return false;
                }
            });
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final ImageView handle;
            final ImageView typeIcon;
            final TextView name;
            final ImageButton visible;
            final ImageButton lock;
            final ImageButton more;

            Holder(View v) {
                super(v);
                card = (MaterialCardView) v.findViewById(R.id.card);
                handle = (ImageView) v.findViewById(R.id.handle);
                typeIcon = (ImageView) v.findViewById(R.id.type_icon);
                name = (TextView) v.findViewById(R.id.name);
                visible = (ImageButton) v.findViewById(R.id.btn_visible);
                lock = (ImageButton) v.findViewById(R.id.btn_lock);
                more = (ImageButton) v.findViewById(R.id.btn_more);
            }
        }
    }

    private void showMenu(View anchor, final Element e) {
        PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
        Menu m = menu.getMenu();
        m.add(0, 1, 0, R.string.layer_rename);
        m.add(0, 2, 1, R.string.layer_duplicate);
        m.add(0, 3, 2, R.string.layer_move_up);
        m.add(0, 4, 3, R.string.layer_move_down);
        m.add(0, 5, 4, R.string.layer_delete);
        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                List<Element> els = session.currentScene().elements;
                int index = els.indexOf(e);
                switch (item.getItemId()) {
                    case 1:
                        renameRequest.onRenameRequested(e);
                        return true;
                    case 2:
                        session.select(e.id);
                        session.duplicateSelected();
                        return true;
                    case 3:
                        // Up in the list means toward the end of the scene's element list.
                        session.moveLayer(index, index + 1);
                        return true;
                    case 4:
                        session.moveLayer(index, index - 1);
                        return true;
                    case 5:
                        session.select(e.id);
                        session.deleteSelected();
                        return true;
                    default:
                        return false;
                }
            }
        });
        menu.show();
    }
}
