package net.vanfleteren.jazygit.features.branches.remote.fetch;

import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.features.branches.remote.RemoteError;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.operation.OperationUpdate;

/**
 * Fetching one remote, right away (ADR 218); one no configuration names any more has nowhere to fetch from, which
 * is said instead.
 */
public final class FetchRemoteUpdate {

    private FetchRemoteUpdate() {}

    public static Next update(Model model, FetchRemoteMsg msg) {
        return switch (msg) {
            case FetchRemoteMsg.Requested(RemoteName remote) ->
                model.repo().remoteSetup().configured(remote)
                        ? OperationUpdate.start(model, new FetchRemoteCmd(remote))
                        : Next.of(model.fail(new RemoteError.NotConfigured(remote)));
        };
    }
}
