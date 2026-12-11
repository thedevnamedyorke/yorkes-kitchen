package com.yorkeskitchen;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** The one list adapter the whole app uses. Give it {@link Row}s. */
public class RowAdapter extends RecyclerView.Adapter<RowAdapter.Holder> {
    private final List<Row> rows = new ArrayList<>();

    /**
     * Shows these rows, redrawing only the ones that changed (ticking one item on the
     * shopping list used to redraw every row on screen).
     */
    public void setRows(List<Row> newRows) {
        List<Row> old = new ArrayList<>(rows);
        List<Row> now = new ArrayList<>(newRows);
        androidx.recyclerview.widget.DiffUtil.DiffResult diff = androidx.recyclerview.widget.DiffUtil.calculateDiff(
                new androidx.recyclerview.widget.DiffUtil.Callback() {
                    @Override public int getOldListSize() { return old.size(); }
                    @Override public int getNewListSize() { return now.size(); }
                    @Override public boolean areItemsTheSame(int o, int n) {
                        Row a = old.get(o), b = now.get(n);
                        return a.header == b.header && a.title.equals(b.title);
                    }
                    @Override public boolean areContentsTheSame(int o, int n) {
                        Row a = old.get(o), b = now.get(n);
                        return a.subtitle.equals(b.subtitle) && a.meta.equals(b.meta) && a.checked == b.checked
                                && a.checkable == b.checkable && a.dimmed == b.dimmed
                                && a.strikeWhenChecked == b.strikeWhenChecked && Ui.sameImage(a.image, b.image)
                                // the rounded panel's corners depend on the neighbours
                                && edge(old, o) == edge(now, n);
                    }
                }, false);
        rows.clear();
        rows.addAll(now);
        diff.dispatchUpdatesTo(this);
    }

    /** 1: first in its panel, 2: last, 3: both (for the rounded corners). */
    private static int edge(List<Row> list, int i) {
        boolean first = i == 0 || list.get(i - 1).header;
        boolean last = i == list.size() - 1 || list.get(i + 1).header;
        return (first ? 1 : 0) | (last ? 2 : 0);
    }

    /** The row at this holder's place now (taps use the newest row, not the one first drawn). */
    private Row current(Holder h, Row fallback) {
        int pos = h.getBindingAdapterPosition();
        return pos >= 0 && pos < rows.size() ? rows.get(pos) : fallback;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.row, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Row r = rows.get(position);
        h.title.setText(r.title);
        h.subtitle.setText(r.subtitle);
        h.subtitle.setVisibility(r.subtitle.isEmpty() || r.header ? View.GONE : View.VISIBLE);
        h.thumb.setVisibility(r.image == null || r.header ? View.GONE : View.VISIBLE);
        h.thumb.setImageDrawable(r.image);
        h.meta.setText(r.meta);
        h.meta.setVisibility(r.meta.isEmpty() ? View.GONE : View.VISIBLE);

        android.content.Context c = h.itemView.getContext();
        android.view.ViewGroup.MarginLayoutParams lp =
                (android.view.ViewGroup.MarginLayoutParams) h.itemView.getLayoutParams();
        if (r.header) {
            h.title.setTypeface(Typeface.DEFAULT_BOLD);
            h.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            h.title.setTextColor(Ui.primaryColor(c));
            h.itemView.setMinimumHeight(0);
            h.itemView.setBackground(null);
            h.itemView.setPadding(Ui.dp(c, 28), Ui.dp(c, 22), Ui.dp(c, 28), Ui.dp(c, 8));
            lp.setMargins(0, 0, 0, 0);
        } else {
            // rows between headers sit together in one rounded panel, with small gaps
            boolean first = position == 0 || rows.get(position - 1).header;
            boolean last = position == rows.size() - 1 || rows.get(position + 1).header;
            h.itemView.setBackground(Ui.groupBackground(c, first, last));
            h.itemView.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12));
            lp.setMargins(Ui.dp(c, 12), 0, Ui.dp(c, 12), last ? 0 : Ui.dp(c, 2));
            h.title.setTypeface(Typeface.DEFAULT);
            h.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            h.title.setTextColor(h.defaultColor);
            h.itemView.setMinimumHeight(Ui.dp(h.itemView.getContext(), 56));
        }

        boolean strike = r.checkable && r.checked && r.strikeWhenChecked;
        h.title.setPaintFlags(strike ? h.title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
                : h.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        h.itemView.setAlpha(r.dimmed || strike ? 0.55f : 1f);

        h.itemView.setLayoutParams(lp);
        h.check.setOnCheckedChangeListener(null);
        h.check.setVisibility(r.checkable && !r.header ? View.VISIBLE : View.GONE);
        h.check.setChecked(r.checked);
        h.check.setOnCheckedChangeListener((b, checked) -> {
            Row now = current(h, r);
            now.checked = checked;
            if (now.onCheck != null) now.onCheck.changed(checked);
            int pos = h.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos);
        });

        if (r.checkable && r.onClick == null) {
            h.itemView.setOnClickListener(v -> h.check.toggle());
        } else if (r.onClick != null) {
            h.itemView.setOnClickListener(v -> {
                Row now = current(h, r);
                if (now.onClick != null) now.onClick.run();
            });
        } else {
            h.itemView.setOnClickListener(null);
            h.itemView.setClickable(false);
        }
        if (r.onLongClick != null) {
            h.itemView.setOnLongClickListener(v -> {
                Row now = current(h, r);
                if (now.onLongClick != null) now.onLongClick.run();
                return true;
            });
        } else {
            h.itemView.setOnLongClickListener(null);
            h.itemView.setLongClickable(false);
        }
    }

    @Override
    public int getItemCount() { return rows.size(); }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title, subtitle, meta;
        final CheckBox check;
        final com.google.android.material.imageview.ShapeableImageView thumb;
        final android.content.res.ColorStateList defaultColor;

        Holder(View v) {
            super(v);
            title = v.findViewById(R.id.title);
            subtitle = v.findViewById(R.id.subtitle);
            meta = v.findViewById(R.id.meta);
            check = v.findViewById(R.id.check);
            thumb = v.findViewById(R.id.thumb);
            thumb.setShapeAppearanceModel(com.google.android.material.shape.ShapeAppearanceModel.builder()
                    .setAllCornerSizes(Ui.dp(v.getContext(), 14)).build());
            defaultColor = title.getTextColors();
        }
    }
}
