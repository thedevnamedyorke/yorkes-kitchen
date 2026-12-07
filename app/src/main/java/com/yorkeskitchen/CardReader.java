package com.yorkeskitchen;

import android.graphics.Rect;

import com.google.mlkit.vision.text.Text;
import com.yorkeskitchen.core.PageLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns what ML Kit read from a photo into text in reading order, plus the line in the
 * biggest letters (usually the recipe's name). The real work is in the core's
 * PageLayout, which is tested; this just hands it the lines and where they were.
 */
public final class CardReader {
    private CardReader() {}

    /** {text in reading order, likely name} */
    public static String[] read(Text text) {
        List<PageLayout.Piece> pieces = new ArrayList<>();
        for (Text.TextBlock b : text.getTextBlocks()) {
            for (Text.Line l : b.getLines()) {
                Rect r = l.getBoundingBox();
                if (r != null) pieces.add(new PageLayout.Piece(l.getText(), r.left, r.top, r.right, r.bottom));
            }
        }
        if (pieces.isEmpty()) return new String[]{text.getText(), ""};
        return new String[]{PageLayout.order(pieces), PageLayout.biggest(pieces)};
    }
}
