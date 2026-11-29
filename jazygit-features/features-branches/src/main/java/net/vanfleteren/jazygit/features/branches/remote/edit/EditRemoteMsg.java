package net.vanfleteren.jazygit.features.branches.remote.edit;

import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

public sealed interface EditRemoteMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return EditRemoteUpdate.update(model, this);
    }

    /**
     * The user asked to add a remote; its name and its URL are still to be entered.
     */
    record AddRequested() implements EditRemoteMsg {}

    /**
     * The user asked to edit the name and the URL of {@code remote}.
     */
    record EditRequested(RemoteName remote) implements EditRemoteMsg {}

    /**
     * The user confirmed the name typed in the popup; the URL is still to be entered.
     */
    record NameConfirmed() implements EditRemoteMsg {}

    /**
     * The user confirmed the URL typed in the popup.
     */
    record UrlConfirmed() implements EditRemoteMsg {}
}
