package net.vanfleteren.jazygit.core.git.files;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.CommitFile;
import net.vanfleteren.jazygit.core.git.model.DiffOptions;
import net.vanfleteren.jazygit.core.git.model.DiffText;
import net.vanfleteren.jazygit.core.git.model.StashMode;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Stash;

/**
 * Listing and changing stashes, as git stash does (ADR 69).
 */
public interface Stashes {

    /**
     * The stashes, newest first.
     */
    Either<GitError, List<Stash>> list();

    /**
     * What the stash {@code sha} stashed, like {@code git stash show}: the changed files, untracked ones too, a
     * summary of the changes, a blank line and the diff, read with {@code options}. Long output is cut off.
     */
    Either<GitError, DiffText> changes(Sha sha, DiffOptions options);

    /**
     * The files the stash {@code sha} changed, untracked ones too.
     */
    Either<GitError, List<CommitFile>> files(Sha sha);

    /**
     * What the stash {@code sha} stashed of {@code files}: only the diff, untracked files too, read with
     * {@code options}. Long output is cut off.
     */
    Either<GitError, DiffText> fileChanges(Sha sha, List<CommitFile> files, DiffOptions options);

    /**
     * Stashes the changes {@code mode} picks under the name {@code message}.
     */
    Either<GitFailure, List<ExecutedCommand>> push(StashMode mode, Option<String> message);

    /**
     * Applies {@code stash} to the working tree and keeps it, staged changes staged again where they still apply.
     */
    Either<GitFailure, List<ExecutedCommand>> apply(Stash stash);

    /**
     * Applies {@code stash} to the working tree and drops it. When that conflicts, the stash is kept.
     */
    Either<GitFailure, List<ExecutedCommand>> pop(Stash stash);

    /**
     * Deletes {@code stash} without applying it.
     */
    Either<GitFailure, List<ExecutedCommand>> drop(Stash stash);
}
