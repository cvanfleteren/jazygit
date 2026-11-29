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
 * Removes the remote {@code remote}, with its remote-tracking branches; one no {@code remote.<name>} section
 * configures, as {@code configured} says, which git refuses to remove, loses the remote-tracking branches left of it.
 */
public record RemoveRemoteCmd(RemoteName remote, boolean configured) implements RemoteCmd {

    public static final Operation REMOVE_REMOTE =
            Operation.of("branches.log.title.removeRemote", "branches.error.removeRemote.failed");

    @Override
    public Operation operation() {
        return REMOVE_REMOTE;
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return configured ? git.remotes().remove(remote) : git.remotes().removeLeftovers(remote);
    }

    /**
     * Open, it closes, as it is gone.
     */
    @Override
    public Option<RemoteName> stillOpen(Option<RemoteName> open) {
        return open.filter(was -> !was.equals(remote));
    }
}
