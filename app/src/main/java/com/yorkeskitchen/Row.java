package com.yorkeskitchen;

/** One line in a list: a section header, or an item with optional tick box. */
public class Row {
    public String title = "";
    public String subtitle = "";
    public String meta = "";
    public boolean header;
    public boolean checkable;
    public boolean checked;
    public boolean dimmed;
    /** Cross the title out when ticked (shopping list). */
    public boolean strikeWhenChecked;
    /** Picture on the left, e.g. the recipe's artwork. */
    public android.graphics.drawable.Drawable image;
    public Runnable onClick;
    public Runnable onLongClick;
    public OnCheck onCheck;

    public interface OnCheck { void changed(boolean checked); }

    public static Row header(String title) {
        Row r = new Row();
        r.title = title;
        r.header = true;
        return r;
    }

    public static Row item(String title, String subtitle, String meta, Runnable onClick) {
        Row r = new Row();
        r.title = title;
        r.subtitle = subtitle == null ? "" : subtitle;
        r.meta = meta == null ? "" : meta;
        r.onClick = onClick;
        return r;
    }

    public Row longClick(Runnable r) { onLongClick = r; return this; }

    public Row image(android.graphics.drawable.Drawable d) { image = d; return this; }
}
