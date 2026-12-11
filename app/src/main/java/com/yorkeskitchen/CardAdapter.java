package com.yorkeskitchen;

import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.imageview.ShapeableImageView;

import java.util.ArrayList;
import java.util.List;

/** Picture cards for recipes (Recipes and This week). Section headers span the full width. */
public class CardAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int CARD = 0, HEADER = 1;

    public static class Card {
        public String title = "", subtitle = "", meta = "";
        /** Label over the top-left of the picture, e.g. "Tomorrow". */
        public String tag = "";
        /** Small label over the top-right, e.g. "♥". */
        public String badge = "";
        public Drawable image;
        public boolean dimmed;
        public boolean header;
        public Runnable onClick, onLongClick;

        public static Card header(String title) {
            Card c = new Card();
            c.title = title;
            c.header = true;
            return c;
        }
    }

    private final List<Card> cards = new ArrayList<>();
    private int imageHeightDp = 130;

    public void setImageHeight(int dp) { imageHeightDp = dp; }

    /** Shows these cards, redrawing only the ones that changed. */
    public void setCards(List<Card> list) {
        List<Card> old = new ArrayList<>(cards);
        List<Card> now = new ArrayList<>(list);
        androidx.recyclerview.widget.DiffUtil.DiffResult diff = androidx.recyclerview.widget.DiffUtil.calculateDiff(
                new androidx.recyclerview.widget.DiffUtil.Callback() {
                    @Override public int getOldListSize() { return old.size(); }
                    @Override public int getNewListSize() { return now.size(); }
                    @Override public boolean areItemsTheSame(int o, int n) {
                        Card a = old.get(o), b = now.get(n);
                        return a.header == b.header && a.title.equals(b.title);
                    }
                    @Override public boolean areContentsTheSame(int o, int n) {
                        Card a = old.get(o), b = now.get(n);
                        return a.subtitle.equals(b.subtitle) && a.meta.equals(b.meta) && a.tag.equals(b.tag)
                                && a.badge.equals(b.badge) && a.dimmed == b.dimmed && Ui.sameImage(a.image, b.image);
                    }
                }, false);
        cards.clear();
        cards.addAll(now);
        diff.dispatchUpdatesTo(this);
    }

    /** The card at this holder's place now, so a tap uses the newest one. */
    private Card current(RecyclerView.ViewHolder h, Card fallback) {
        int pos = h.getBindingAdapterPosition();
        return pos >= 0 && pos < cards.size() ? cards.get(pos) : fallback;
    }

    public boolean isHeader(int position) {
        return position >= 0 && position < cards.size() && cards.get(position).header;
    }

    @Override
    public int getItemViewType(int position) {
        return cards.get(position).header ? HEADER : CARD;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (type == HEADER) return new HeaderHolder(inf.inflate(R.layout.row, parent, false));
        return new CardHolder(inf.inflate(R.layout.item_card, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Card c = cards.get(position);
        if (holder instanceof HeaderHolder) {
            TextView t = ((HeaderHolder) holder).title;
            t.setText(c.title);
            t.setTextColor(Ui.primaryColor(t.getContext()));
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            holder.itemView.setMinimumHeight(0);
            return;
        }
        CardHolder h = (CardHolder) holder;
        h.title.setText(c.title);
        h.subtitle.setText(c.subtitle);
        h.subtitle.setVisibility(c.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        h.meta.setText(c.meta);
        h.meta.setVisibility(c.meta.isEmpty() ? View.GONE : View.VISIBLE);
        h.tag.setText(c.tag);
        h.tag.setVisibility(c.tag.isEmpty() ? View.GONE : View.VISIBLE);
        h.badge.setText(c.badge);
        h.badge.setVisibility(c.badge.isEmpty() ? View.GONE : View.VISIBLE);
        h.image.getLayoutParams().height = Ui.dp(h.image.getContext(), imageHeightDp);
        h.image.setImageDrawable(c.image);
        h.itemView.setAlpha(c.dimmed ? 0.55f : 1f);
        h.card.setOnClickListener(c.onClick == null ? null : v -> {
            Card now = current(h, c);
            if (now.onClick != null) now.onClick.run();
        });
        h.card.setOnLongClickListener(c.onLongClick == null ? null : v -> {
            Card now = current(h, c);
            if (now.onLongClick != null) now.onLongClick.run();
            return true;
        });
    }

    @Override
    public int getItemCount() { return cards.size(); }

    static class HeaderHolder extends RecyclerView.ViewHolder {
        final TextView title;

        HeaderHolder(View v) {
            super(v);
            title = v.findViewById(R.id.title);
        }
    }

    static class CardHolder extends RecyclerView.ViewHolder {
        final View card;
        final ShapeableImageView image;
        final TextView title, subtitle, meta, tag, badge;

        CardHolder(View v) {
            super(v);
            card = v.findViewById(R.id.card);
            image = v.findViewById(R.id.image);
            title = v.findViewById(R.id.title);
            subtitle = v.findViewById(R.id.subtitle);
            meta = v.findViewById(R.id.meta);
            tag = v.findViewById(R.id.tag);
            badge = v.findViewById(R.id.badge);
        }
    }
}
