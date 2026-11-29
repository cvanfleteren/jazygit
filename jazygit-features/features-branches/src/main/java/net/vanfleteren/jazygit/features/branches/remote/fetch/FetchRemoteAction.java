package net.vanfleteren.jazygit.features.branches.remote.fetch;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Fetching the selected remote alone (ADR 218).
 */
public final class FetchRemoteAction {

    public static final FeatureAction ACTION = FeatureAction.ofKeys(keys -> keys.add(
            Scopes.REMOTES, Binding.onSelected("f", "branches.help.remotes.fetch", FetchRemoteMsg.Requested::new)));

    private FetchRemoteAction() {}
}
