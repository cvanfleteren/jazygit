package net.vanfleteren.jazygit.features.branches.branch.push;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Pushing the selected branch, or the checked out one wherever the focus is.
 */
public final class PushAction {

    public static final FeatureAction ACTION = new FeatureAction(
            keys -> keys.add(
                            Scopes.BRANCHES,
                            Binding.onSelected("P", "branches.help.branches.push", PushMsg.Requested::new))
                    // Wherever the focus is, the checked out branch; the branches pane's own key, the selected one.
                    .global(Keymap.Global.Dispatching.ofChar(
                            'P', "branches.help.global.push", PushMsg.CheckedOutRequested::new)),
            PushDialogs::popups);

    private PushAction() {}
}
