package net.vanfleteren.jazygit.app.keys;

import io.vavr.collection.List;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Scope;
import net.vanfleteren.jazygit.kernel.ui.keys.PaneMoves;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * The keys that move in the kernel's panes that their widgets take themselves, for the help to list (
 * {@link PaneMoves}). Several features add keys to each of these panes, so none of them owns their moves; the features
 * add those of the panes they bring.
 */
final class KernelPaneMoves {

    /**
     * The panes of the left column that are lists.
     */
    private static final List<Scope<?>> LISTS = List.of(
            Scopes.COMMITS,
            Scopes.REFLOG,
            Scopes.STASH,
            Scopes.BRANCHES,
            Scopes.REMOTE_BRANCHES,
            Scopes.BRANCH_COMMITS,
            Scopes.DIVERGENCE,
            Scopes.TAGS,
            Scopes.WORKTREES,
            Scopes.REMOTES);

    private KernelPaneMoves() {}

    static Keymap register(Keymap keys) {
        Keymap lists = LISTS.foldLeft(keys, PaneMoves::list);
        Keymap trees = List.<Scope<?>>of(Scopes.FILES, Scopes.COMMIT_FILES).foldLeft(lists, PaneMoves::tree);
        return List.<Scope<?>>of(Scopes.DIFF, Scopes.REMARKED_DIFF).foldLeft(trees, PaneMoves::withCursor);
    }
}
