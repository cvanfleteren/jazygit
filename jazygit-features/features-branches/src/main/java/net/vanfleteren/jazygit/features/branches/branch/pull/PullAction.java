package net.vanfleteren.jazygit.features.branches.branch.pull;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Pulling the selected branch, or fast-forwarding it, or pulling the checked out one wherever the focus is.
 */
public final class PullAction {

    public static final FeatureAction ACTION = new FeatureAction(
            keys -> keys.add(
                            Scopes.BRANCHES,
                            Binding.onSelected("p", "branches.help.branches.pull", PullMsg.Requested::new))
                    // Wherever the focus is, the checked out branch; the branches pane's own key, the selected one.
                    .global(Keymap.Global.Dispatching.ofChar(
                            'p', "branches.help.global.pull", PullMsg.CheckedOutRequested::new)),
            PullDialogs::popups);

    private PullAction() {}
}
