package net.vanfleteren.jazygit.features.branches.tag.push;

import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

public sealed interface PushTagMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return PushTagUpdate.update(model, this);
    }

    /**
     * The user asked to push {@code tag}; it is still to be confirmed.
     */
    record Requested(Tag tag) implements PushTagMsg {}

    /**
     * The user confirmed pushing the tag to the remote the dialog named.
     */
    record Confirmed() implements PushTagMsg {}
}
