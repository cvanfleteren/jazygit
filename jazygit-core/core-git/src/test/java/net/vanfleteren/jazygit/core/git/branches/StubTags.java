package net.vanfleteren.jazygit.core.git.branches;

import static net.vanfleteren.jazygit.core.git.StubGit.ran;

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
 * {@link Tags} for tests: no tags, and changing them succeeds without running anything. Fakes override what they need.
 */
public interface StubTags extends Tags {

    @Override
    default Either<GitError, List<TagEntry>> list() {
        return Either.right(List.empty());
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> create(Tag tag, Revision at, Option<String> message) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> delete(Tag tag) {
        return ran();
    }
}
