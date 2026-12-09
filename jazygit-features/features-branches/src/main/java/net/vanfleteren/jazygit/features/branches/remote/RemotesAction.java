package net.vanfleteren.jazygit.features.branches.remote;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Opening the highlighted remote, for its branches, and going back to the remotes (ADR 218).
 */
public final class RemotesAction {

    public static final FeatureAction ACTION = FeatureAction.ofKeys(keys -> keys.moving(
                    Scopes.REMOTES,
                    Binding.onSelected(Keymap.ENTER, "branches.help.remotes.open", RemotesMsg.Opened::new))
            .moving(
                    Scopes.REMOTE_BRANCHES,
                    Binding.always(Keymap.ESCAPE, "branches.help.remoteBranches.close", RemotesMsg.Closed::new)));

    private RemotesAction() {}
}
