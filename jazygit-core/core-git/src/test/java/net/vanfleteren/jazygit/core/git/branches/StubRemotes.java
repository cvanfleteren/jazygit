package net.vanfleteren.jazygit.core.git.branches;

import static net.vanfleteren.jazygit.core.git.StubGit.ran;

import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.control.Either;
import net.vanfleteren.jazygit.core.git.model.CommitFile;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.core.git.model.PullMode;
import net.vanfleteren.jazygit.core.git.model.PushMode;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.PullRequestCommits;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.core.repo.Tag;

/**
 * {@link Remotes} for tests: no remotes, and pushing, pulling and fetching succeed without running anything. Fakes
 * override what they need.
 */
public interface StubRemotes extends Remotes {

    @Override
    default Either<GitError, List<RemoteName>> list() {
        return Either.right(List.empty());
    }

    @Override
    default Either<GitError, Map<RemoteName, RemoteUrl>> urls() {
        return Either.right(HashMap.empty());
    }

    @Override
    default Either<GitError, Map<RemoteName, String>> setting(String key) {
        return Either.right(HashMap.empty());
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> add(RemoteName name, RemoteUrl url) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> rename(RemoteName from, RemoteName to) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> setUrl(RemoteName name, RemoteUrl url) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> remove(RemoteName name) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> removeLeftovers(RemoteName name) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> push(BranchName branch, RemoteBranch upstream, PushMode mode) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> pushSettingUpstream(BranchName branch, RemoteBranch upstream) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> pushAll(RemoteName remote, List<Remotes.Push> branches) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> pull(PullMode mode) {
        return ran();
    }

    @Override
    default Either<GitError, Boolean> pullConfigured(BranchName branch) {
        return Either.right(true);
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> savePullMode(PullMode mode) {
        return ran();
    }

    @Override
    // A fetch changes what the stub has, as far as anything can tell.
    default Either<GitFailure, Boolean> fetch(RemoteName remote) {
        return Either.right(true);
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> fetchNow(RemoteName remote) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> fetchBranches(RemoteName remote, List<BranchName> branches) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> fastForward(BranchName branch, BranchRef upstream) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> deleteBranch(
            BranchName name, RemoteBranch remote, DeleteScope scope) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> deleteRemoteBranch(RemoteBranch remote) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> pushTag(RemoteName remote, Tag tag) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> deleteRemoteTag(RemoteName remote, Tag tag) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> deleteTag(Tag tag, RemoteName remote, DeleteScope scope) {
        return ran();
    }

    @Override
    default Either<GitFailure, List<ExecutedCommand>> renameUpstream(BranchName branch, RemoteBranch upstream) {
        return ran();
    }

    @Override
    default Either<GitError, List<CommitFile>> pullRequestFiles(PullRequestCommits commits) {
        return Either.right(List.empty());
    }
}
