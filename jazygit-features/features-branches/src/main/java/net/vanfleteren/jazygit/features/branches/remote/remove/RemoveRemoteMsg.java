package net.vanfleteren.jazygit.features.branches.remote.remove;

import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

public sealed interface RemoveRemoteMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return RemoveRemoteUpdate.update(model, this);
    }

    /**
     * The user asked to remove {@code remote}; it is still to be confirmed.
     */
    record Requested(RemoteName remote) implements RemoveRemoteMsg {}

    /**
     * The user confirmed removing the remote.
     */
    record Confirmed() implements RemoveRemoteMsg {}
}
