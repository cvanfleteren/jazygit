package net.vanfleteren.jazygit.features.branches.tag.push;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Pushes {@code tag} to {@code remote}.
 */
public record PushTagCmd(Tag tag, RemoteName remote) implements TagCmd {

    public static final Operation PUSH_TAG =
            Operation.of("branches.log.title.pushTag", "branches.error.pushTag.failed");

    @Override
    public Operation operation() {
        return PUSH_TAG;
    }

    @Override
    public Option<Guard> guard() {
        return Option.of(Guard.REMOTE_REFS);
    }

    @Override
    public boolean changesForge() {
        return true;
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return git.remotes().pushTag(remote, tag);
    }
}
