package net.vanfleteren.jazygit.kernel.ui.keys;

import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Scope;

/**
 * The keys that move in a pane that its widget takes itself, rather than the keymap: TamboUI's list and tree, and the
 * content panel's scroll area. They are listed in the help among the keys that move, and do nothing from there. The
 * owner of a pane adds those of its kind once.
 */
public final class PaneMoves {

    private PaneMoves() {}

    /**
     * {@code keys} with the moves of a list, as the panes of the left column are: the arrows, a page and the ends,
     * and Right into what the content panel shows of the row.
     */
    public static <S> Keymap list(Keymap keys, Scope<S> scope) {
        return keys.moving(
                scope,
                Binding.listedOnly("↑/↓", "help.moves.list.row"),
                Binding.listedOnly("PgUp/PgDn", "help.moves.list.page"),
                Binding.listedOnly("Home/End", "help.moves.list.ends"),
                Binding.listedOnly("→", "help.moves.list.content"));
    }

    /**
     * {@code keys} with the moves of a tree of files: those of a list, with Left and Right closing and opening a
     * directory.
     */
    public static <S> Keymap tree(Keymap keys, Scope<S> scope) {
        return keys.moving(
                scope,
                Binding.listedOnly("↑/↓", "help.moves.list.row"),
                Binding.listedOnly("PgUp/PgDn", "help.moves.list.page"),
                Binding.listedOnly("Home/End", "help.moves.list.ends"),
                Binding.listedOnly("←/→", "help.moves.tree.directory"));
    }

    /**
     * {@code keys} with the moves of what the content panel shows with a cursor, as a rich diff: j and k move it, as
     * the arrows do, and the area scrolls sideways.
     */
    public static <S> Keymap withCursor(Keymap keys, Scope<S> scope) {
        return keys.moving(
                scope,
                Binding.listedOnly("↑/↓", "help.moves.area.cursor"),
                Binding.listedOnly("j/k", "help.moves.area.cursorOnly"),
                Binding.listedOnly("PgUp/PgDn", "help.moves.area.page"),
                Binding.listedOnly("Home/End", "help.moves.area.ends"),
                Binding.listedOnly("←/→ h/l", "help.moves.area.sideways"),
                Binding.listedOnly("H/L", "help.moves.area.farSideways"),
                Binding.listedOnly(Keymap.ESCAPE, "help.moves.area.back"));
    }

    /**
     * {@code keys} with the moves of what the content panel shows without a cursor, which only scrolls.
     */
    public static <S> Keymap scrolled(Keymap keys, Scope<S> scope) {
        return keys.moving(
                scope,
                Binding.listedOnly("↑/↓", "help.moves.area.line"),
                Binding.listedOnly("PgUp/PgDn", "help.moves.area.page"),
                Binding.listedOnly("Home/End", "help.moves.area.ends"),
                Binding.listedOnly("←/→ h/l", "help.moves.area.sideways"),
                Binding.listedOnly("H/L", "help.moves.area.farSideways"),
                Binding.listedOnly(Keymap.ESCAPE, "help.moves.area.back"));
    }
}
