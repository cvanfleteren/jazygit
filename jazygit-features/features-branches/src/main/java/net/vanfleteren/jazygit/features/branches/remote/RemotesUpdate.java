package net.vanfleteren.jazygit.features.branches.remote;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.operation.OperationUpdate;

/**
 * Which remote the remotes tab has open (ADR 218): the one Enter opened, until Escape; it follows a rename, and closes
 * once removed.
 */
public final class RemotesUpdate {

    private RemotesUpdate() {}

    public static Next update(Model model, RemotesMsg msg) {
        return switch (msg) {
            case RemotesMsg.Opened(RemoteName remote) -> Next.of(shown(model, Option.of(remote)));
            case RemotesMsg.Closed() -> Next.of(shown(model, Option.none()));
            case RemotesMsg.Changed(RemoteCmd cmd, List<ExecutedCommand> commands) ->
                OperationUpdate.succeeded(
                        open(model, cmd.stillOpen(model.repoView().branches().remote())), cmd, commands);
        };
    }

    private static Model open(Model model, Option<RemoteName> remote) {
        return model.mapRepoView(repoView -> repoView.mapBranches(branches -> branches.withRemote(remote)));
    }

    /**
     * {@code model} with {@code remote} opened or closed by the user: the remote highlighted before, which has no log,
     * is forgotten, so that a list without rows says nothing of it; the list shown says what it highlights next.
     */
    private static Model shown(Model model, Option<RemoteName> remote) {
        return open(model, remote)
                .mapRepoView(repoView -> repoView.mapBranches(branches -> branches.withNoLog(Option.none())));
    }
}
