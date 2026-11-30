package net.vanfleteren.jazygit.features.changes.undo;

import net.vanfleteren.jazygit.kernel.ui.Feature;
import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Undoing the last move of HEAD, as its reflog records it, with {@code z} in the log and the reflog (ADR 219).
 */
public final class UndoFeature {

    /**
     * Its key, in the log and the reflog alike, and its dialogs.
     */
    public static final Feature FEATURE = Feature.of(new FeatureAction(
            keys -> keys.add(Scopes.COMMITS, Binding.always("z", "changes.help.commits.undo", UndoMsg.Requested::new))
                    .add(Scopes.REFLOG, Binding.always("z", "changes.help.commits.undo", UndoMsg.Requested::new)),
            UndoDialogs::popups));

    private UndoFeature() {}
}
