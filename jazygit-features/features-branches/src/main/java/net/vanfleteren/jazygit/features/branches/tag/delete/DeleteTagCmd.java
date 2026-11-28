package net.vanfleteren.jazygit.features.branches.tag.delete;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Deletes {@code tag} where {@code scope} says: here, on {@code remote}, or both. With both, the remote one goes
 * first, so a failure there leaves the local tag, to try again with.
 */
public record DeleteTagCmd(Tag tag, Option<RemoteName> remote, DeleteScope scope) implements TagCmd {

    public static final Operation DELETE_TAG =
            Operation.of("branches.log.title.deleteTag", "branches.error.deleteTag.failed");

    /**
     * Deletes only the local {@code tag}.
     */
    public static DeleteTagCmd local(Tag tag) {
        return new DeleteTagCmd(tag, Option.none(), DeleteScope.LOCAL);
    }

    @Override
    public Operation operation() {
        return DELETE_TAG;
    }

    @Override
    public Option<Guard> guard() {
        return onRemote().map(on -> Guard.REMOTE_REFS);
    }

    @Override
    public boolean changesForge() {
        return onRemote().isDefined();
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return GitFailure.sequence(
                () -> onRemote()
                        .map(on -> git.remotes().deleteRemoteTag(on, tag))
                        .getOrElse(GitFailure::nothing),
                () -> scope.local() ? git.tags().delete(tag) : GitFailure.nothing());
    }

    /**
     * The remote it is deleted on, if it is.
     */
    private Option<RemoteName> onRemote() {
        return remote.filter(on -> scope.remote());
    }
}
