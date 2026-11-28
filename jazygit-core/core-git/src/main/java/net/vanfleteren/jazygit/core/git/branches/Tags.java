package net.vanfleteren.jazygit.core.git.branches;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;

/**
 * Listing, creating and deleting the tags of the repository, as git tag does (ADR 69, 216). Pushing them and deleting
 * them on a remote talks to the remote, so it is the {@link Remotes}'.
 */
public interface Tags {

    /**
     * The tags, newest first: an annotated one by when it was made, a lightweight one by when its commit was. A tag of
     * anything but a commit is left out.
     */
    Either<GitError, List<TagEntry>> list();

    /**
     * Tags {@code at} as {@code tag}: annotated with {@code message} when given, else lightweight. Git refuses a tag
     * that is there already.
     */
    Either<GitFailure, List<ExecutedCommand>> create(Tag tag, Revision at, Option<String> message);

    /**
     * Deletes the local {@code tag}; the remotes keep theirs.
     */
    Either<GitFailure, List<ExecutedCommand>> delete(Tag tag);
}
