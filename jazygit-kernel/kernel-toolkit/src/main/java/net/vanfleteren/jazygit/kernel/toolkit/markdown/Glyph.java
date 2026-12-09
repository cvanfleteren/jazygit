package net.vanfleteren.jazygit.kernel.toolkit.markdown;

import dev.tamboui.style.Style;

/**
 * What a cell of the terminal draws: its style, and its symbol.
 */
record Glyph(Style style, String symbol) {

    /**
     * A blank cell.
     */
    static final Glyph BLANK = new Glyph(Style.EMPTY, " ");
}
