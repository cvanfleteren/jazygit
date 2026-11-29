package net.vanfleteren.jazygit.features.branches.remote.edit;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.util.function.Supplier;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.features.branches.remote.RemoteCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Renames the remote {@code remote} to {@code name}, when that is another name, then points it at {@code url}, when
 * given: only what changed runs.
 */
public record EditRemoteCmd(RemoteName remote, RemoteName name, Option<RemoteUrl> url) implements RemoteCmd {

    public static final Operation EDIT_REMOTE =
            Operation.of("branches.log.title.editRemote", "branches.error.editRemote.failed");

    @Override
    public Operation operation() {
        return EDIT_REMOTE;
    }

    /**
     * Renamed first, so that the URL is set on the remote under its new name.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        List<Supplier<Either<GitFailure, List<ExecutedCommand>>>> steps = List.of(
                        Option.<Supplier<Either<GitFailure, List<ExecutedCommand>>>>when(
                                !name.equals(remote), () -> () -> git.remotes().rename(remote, name)),
                        url.<Supplier<Either<GitFailure, List<ExecutedCommand>>>>map(
                                to -> () -> git.remotes().setUrl(name, to)))
                .flatMap(step -> step);
        return GitFailure.sequence(steps);
    }

    /**
     * Open, it stays open under its new name.
     */
    @Override
    public Option<RemoteName> stillOpen(Option<RemoteName> open) {
        return open.map(was -> was.equals(remote) ? name : was);
    }
}
