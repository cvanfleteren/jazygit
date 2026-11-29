package net.vanfleteren.jazygit.features.branches.remote.fetch;

import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

public sealed interface FetchRemoteMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return FetchRemoteUpdate.update(model, this);
    }

    /**
     * The user asked to fetch {@code remote} alone.
     */
    record Requested(RemoteName remote) implements FetchRemoteMsg {}
}
