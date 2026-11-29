package net.vanfleteren.jazygit.features.branches.remote.remove;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.features.branches.remote.RemoteCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Removes the remote {@code remote}, with its remote-tracking branches.
 */
public record RemoveRemoteCmd(RemoteName remote) implements RemoteCmd {

    public static final Operation REMOVE_REMOTE =
            Operation.of("branches.log.title.removeRemote", "branches.error.removeRemote.failed");

    @Override
    public Operation operation() {
        return REMOVE_REMOTE;
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return git.remotes().remove(remote);
    }

    /**
     * Open, it closes, as it is gone.
     */
    @Override
    public Option<RemoteName> stillOpen(Option<RemoteName> open) {
        return open.filter(was -> !was.equals(remote));
    }
}
