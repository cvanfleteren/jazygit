package net.vanfleteren.jazygit.features.branches.remote.fetch;

import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.operation.OperationUpdate;

/**
 * Fetching one remote, right away (ADR 218).
 */
public final class FetchRemoteUpdate {

    private FetchRemoteUpdate() {}

    public static Next update(Model model, FetchRemoteMsg msg) {
        return switch (msg) {
            case FetchRemoteMsg.Requested(RemoteName remote) ->
                OperationUpdate.start(model, new FetchRemoteCmd(remote));
        };
    }
}
