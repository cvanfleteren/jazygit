package net.vanfleteren.jazygit.features.branches.tag.create;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Tags {@code at} as {@code tag}: annotated with {@code message} when given, else lightweight.
 */
public record CreateTagCmd(Tag tag, Revision at, Option<String> message) implements TagCmd {

    public static final Operation CREATE_TAG =
            Operation.of("branches.log.title.createTag", "branches.error.createTag.failed");

    @Override
    public Operation operation() {
        return CREATE_TAG;
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return git.tags().create(tag, at, message);
    }
}
