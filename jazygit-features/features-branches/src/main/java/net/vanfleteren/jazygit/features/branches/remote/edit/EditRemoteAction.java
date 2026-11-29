package net.vanfleteren.jazygit.features.branches.remote.edit;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Adding a remote, and editing the name and the URL of the selected one (ADR 218).
 */
public final class EditRemoteAction {

    public static final FeatureAction ACTION = new FeatureAction(
            keys -> keys.add(
                            Scopes.REMOTES,
                            Binding.always("n", "branches.help.remotes.add", EditRemoteMsg.AddRequested::new))
                    .add(
                            Scopes.REMOTES,
                            Binding.onSelected("e", "branches.help.remotes.edit", EditRemoteMsg.EditRequested::new)),
            EditRemoteDialogs::popups);

    private EditRemoteAction() {}
}
