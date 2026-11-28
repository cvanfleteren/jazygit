package net.vanfleteren.jazygit.features.branches.tag.create;

import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

public sealed interface CreateTagMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return CreateTagUpdate.update(model, this);
    }

    /**
     * The user asked to tag {@code at}; the name is still to be entered.
     */
    record Requested(Revision at) implements CreateTagMsg {}

    /**
     * The user confirmed the name typed in the popup; the message is still to be entered.
     */
    record NameConfirmed() implements CreateTagMsg {}

    /**
     * The user confirmed the message typed in the popup, empty for a lightweight tag.
     */
    record MessageConfirmed() implements CreateTagMsg {}
}
