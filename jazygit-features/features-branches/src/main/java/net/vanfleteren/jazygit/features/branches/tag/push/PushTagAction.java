package net.vanfleteren.jazygit.features.branches.tag.push;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Pushing the selected tag to the remote (ADR 216).
 */
public final class PushTagAction {

    public static final FeatureAction ACTION = new FeatureAction(
            keys -> keys.add(
                    Scopes.TAGS,
                    Binding.onSelected("P", "branches.help.tags.push", entry -> new PushTagMsg.Requested(entry.tag()))),
            PushTagDialogs::popups);

    private PushTagAction() {}
}
