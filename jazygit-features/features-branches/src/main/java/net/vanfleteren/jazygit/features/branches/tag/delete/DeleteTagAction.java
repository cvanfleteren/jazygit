package net.vanfleteren.jazygit.features.branches.tag.delete;

import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Deleting the selected tag, here, on the remote, or both (ADR 216).
 */
public final class DeleteTagAction {

    public static final FeatureAction ACTION = new FeatureAction(
            keys -> keys.add(
                    Scopes.TAGS,
                    Binding.onSelected(
                            "d", "branches.help.tags.delete", entry -> new DeleteTagMsg.Requested(entry.tag()))),
            DeleteTagDialogs::popups);

    private DeleteTagAction() {}
}
