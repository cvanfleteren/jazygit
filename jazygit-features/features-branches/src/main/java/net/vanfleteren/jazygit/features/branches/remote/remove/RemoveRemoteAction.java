package net.vanfleteren.jazygit.features.branches.remote.remove;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Removing the selected remote, once confirmed (ADR 218).
 */
public final class RemoveRemoteAction {

    public static final FeatureAction ACTION = new FeatureAction(
            keys -> keys.add(
                    Scopes.REMOTES,
                    Binding.onSelected("d", "branches.help.remotes.remove", RemoveRemoteMsg.Requested::new)),
            RemoveRemoteDialogs::popups);

    private RemoveRemoteAction() {}
}
