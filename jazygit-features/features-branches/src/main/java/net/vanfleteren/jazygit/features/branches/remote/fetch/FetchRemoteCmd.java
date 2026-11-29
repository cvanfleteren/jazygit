package net.vanfleteren.jazygit.features.branches.remote.fetch;

import io.vavr.collection.List;
import io.vavr.control.Either;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.features.branches.remote.RemoteCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Fetches {@code remote} alone, as the user asked for it: ssh may ask, as for a push.
 */
public record FetchRemoteCmd(RemoteName remote) implements RemoteCmd {

    public static final Operation FETCH_REMOTE =
            Operation.of("branches.log.title.fetchRemote", "branches.error.fetchRemote.failed");

    @Override
    public Operation operation() {
        return FETCH_REMOTE;
    }

    /**
     * A fetch changes only what is known here of the remote.
     */
    @Override
    public boolean changesForge() {
        return false;
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return git.remotes().fetchNow(remote);
    }
}
