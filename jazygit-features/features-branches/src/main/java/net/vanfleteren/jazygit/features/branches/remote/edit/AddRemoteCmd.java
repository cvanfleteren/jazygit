package net.vanfleteren.jazygit.features.branches.remote.edit;

import io.vavr.collection.List;
import io.vavr.control.Either;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.features.branches.remote.RemoteCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Adds the remote {@code remote} at {@code url}, and fetches it, so that opening it lists its branches. A failed fetch
 * leaves it added.
 */
public record AddRemoteCmd(RemoteName remote, RemoteUrl url) implements RemoteCmd {

    public static final Operation ADD_REMOTE =
            Operation.of("branches.log.title.addRemote", "branches.error.addRemote.failed");

    @Override
    public Operation operation() {
        return ADD_REMOTE;
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return git.remotes().add(remote, url);
    }
}
