package net.vanfleteren.jazygit.features.branches.remote;

import io.vavr.collection.List;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

/**
 * Opening a remote in the remotes tab of the branches pane, for its branches, going back to the remotes, and what an
 * operation on a remote did to the one open (ADR 218).
 */
public sealed interface RemotesMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return RemotesUpdate.update(model, this);
    }

    /**
     * The user asked for the branches of {@code remote}, in place of the remotes.
     */
    record Opened(RemoteName remote) implements RemotesMsg {}

    /**
     * The user went back from the branches of the remote to the remotes.
     */
    record Closed() implements RemotesMsg {}

    /**
     * {@code cmd} changed the remotes, running {@code commands}.
     */
    record Changed(RemoteCmd cmd, List<ExecutedCommand> commands) implements RemotesMsg {}
}
