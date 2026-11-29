package net.vanfleteren.jazygit.core.git.branches;

import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.control.Either;
import net.vanfleteren.jazygit.core.git.files.Diffs;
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
 * The remotes, and everything that talks to them: pushing, pulling and fetching, deleting a branch on its remote and
 * fetching the commits of a pull request. It is the only role that passes git the credentials (ADR 69).
 */
public interface Remotes {

    // The remotes, as git remote lists them.

    /**
     * The remotes that fetching all fetches from: all of them but those with {@code skipFetchAll} set.
     */
    Either<GitError, List<RemoteName>> list();

    /**
     * The URL of each remote, by its name.
     */
    Either<GitError, Map<RemoteName, RemoteUrl>> urls();

    /**
     * The value of {@code remote.<name>.<key>} of each remote that has it, by its name: a setting a tool keeps on a
     * remote, as gh's {@code gh-resolved} (ADR 177).
     */
    Either<GitError, Map<RemoteName, String>> setting(String key);

    // Changing the remotes, as git remote does (ADR 218).

    /**
     * Adds the remote {@code name}, fetched from and pushed to at {@code url}, and fetches it, as the user asked for
     * it ({@link #fetchNow}). A failed fetch leaves the remote added, and fails with the commands run.
     */
    Either<GitFailure, List<ExecutedCommand>> add(RemoteName name, RemoteUrl url);

    /**
     * Renames the remote {@code from} to {@code to}: git moves its remote-tracking branches, and the local branches
     * that follow one of them follow it under its new name.
     */
    Either<GitFailure, List<ExecutedCommand>> rename(RemoteName from, RemoteName to);

    /**
     * Points the remote {@code name} at {@code url}, which it is then fetched from; a push URL of its own stays.
     */
    Either<GitFailure, List<ExecutedCommand>> setUrl(RemoteName name, RemoteUrl url);

    /**
     * Removes the remote {@code name}: its remote-tracking branches go, and the local branches that followed one of
     * them follow nothing.
     */
    Either<GitFailure, List<ExecutedCommand>> remove(RemoteName name);

    /**
     * Deletes the remote-tracking branches of {@code name}, a remote no configuration names any more, which
     * {@link #remove} refuses: what is left of it once its {@code remote.<name>} section went.
     */
    Either<GitFailure, List<ExecutedCommand>> removeLeftovers(RemoteName name);

    // Pushing branches, as git push does.

    /**
     * Pushes the local branch {@code branch}, which tracks {@code upstream}, where {@code push.default} says: to
     * {@code upstream}, or to the branch of the same name on its remote.
     *
     * @return the command lines that were run, or why git failed; {@link GitError.PushRefused} when
     *     {@code push.default} does not push the branch there, before anything is pushed
     */
    Either<GitFailure, List<ExecutedCommand>> push(BranchName branch, RemoteBranch upstream, PushMode mode);

    /**
     * Pushes the local branch {@code branch} to {@code upstream}, which becomes its upstream once the push
     * succeeded.
     */
    Either<GitFailure, List<ExecutedCommand>> pushSettingUpstream(BranchName branch, RemoteBranch upstream);

    /**
     * Pushes each local branch of {@code branches} to its target on {@code remote}, all of them or none, each only
     * while it is on the remote as last fetched, and each then tracking it (ADR 74).
     */
    Either<GitFailure, List<ExecutedCommand>> pushAll(RemoteName remote, List<Push> branches);

    // Pulling the checked out branch, as git pull does.

    /**
     * Pulls the checked out branch from its upstream, as {@code mode} says, without asking for a merge message. A pull
     * that stops on conflicts is left so, and fails with {@link GitError.StoppedOnConflicts}.
     */
    Either<GitFailure, List<ExecutedCommand>> pull(PullMode mode);

    /**
     * Whether git has been told how to pull the diverged {@code branch}: {@code branch.<name>.rebase},
     * {@code pull.rebase} or {@code pull.ff} is set, in any of git's configuration files. Without any, git refuses such
     * a pull.
     */
    Either<GitError, Boolean> pullConfigured(BranchName branch);

    /**
     * Tells git, in the configuration of the repository, to pull as {@code mode} says from now on: {@code pull.rebase}
     * becomes {@code true} for {@link PullMode#REBASE} and {@code false} for {@link PullMode#MERGE}.
     * {@link PullMode#CONFIGURED} changes nothing.
     */
    Either<GitFailure, List<ExecutedCommand>> savePullMode(PullMode mode);

    // Fetching from the remotes, as git fetch does.

    /**
     * Fetches from {@code remote}, and tells whether that changed a remote-tracking branch: one moved, came or went.
     * It never asks for credentials or passphrases: what would need them fails.
     */
    Either<GitFailure, Boolean> fetch(RemoteName remote);

    /**
     * Fetches from {@code remote}, pruning as {@link #fetch} does, as the user asked for it: ssh may ask the user for
     * a passphrase or about an unknown host, as for a push (ADR 218).
     */
    Either<GitFailure, List<ExecutedCommand>> fetchNow(RemoteName remote);

    /**
     * Fetches only {@code branches} from {@code remote}, each into its remote-tracking branch, whatever the fetch
     * refspec of the remote says, and moves those also when that is no fast-forward, as a fetch does (ADR 99).
     */
    Either<GitFailure, List<ExecutedCommand>> fetchBranches(RemoteName remote, List<BranchName> branches);

    /**
     * Fast-forwards the local branch {@code branch}, which is not checked out, to {@code upstream}, the branch it
     * tracks. Fails when that is not a fast-forward.
     */
    Either<GitFailure, List<ExecutedCommand>> fastForward(BranchName branch, BranchRef upstream);

    // Deleting branches on their remote.

    /**
     * Deletes the branch {@code name}, locally and/or {@code remote}, the branch it is pushed to. With both, the
     * remote one goes first, so a failure leaves the local branch in place. Locally, git refuses a branch that is
     * not merged, which is a {@link GitError.NotFullyMerged}.
     */
    Either<GitFailure, List<ExecutedCommand>> deleteBranch(BranchName name, RemoteBranch remote, DeleteScope scope);

    /**
     * Deletes {@code remote} on its remote.
     */
    Either<GitFailure, List<ExecutedCommand>> deleteRemoteBranch(RemoteBranch remote);

    // Pushing tags and deleting them on a remote (ADR 216).

    /**
     * Pushes {@code tag} to {@code remote}, under its own name. The remote refuses a tag it has already when that is
     * on another commit.
     */
    Either<GitFailure, List<ExecutedCommand>> pushTag(RemoteName remote, Tag tag);

    /**
     * Deletes {@code tag} on {@code remote}; the local tag stays.
     */
    Either<GitFailure, List<ExecutedCommand>> deleteRemoteTag(RemoteName remote, Tag tag);

    /**
     * Deletes {@code tag} here and/or on {@code remote}, as {@code scope} says. With both, the remote one goes first,
     * so a failure there leaves the local tag; one the remote does not have counts as deleted there, as nothing shows
     * whether it was ever pushed. On the remote only, that is a failure.
     */
    Either<GitFailure, List<ExecutedCommand>> deleteTag(Tag tag, RemoteName remote, DeleteScope scope);

    // Renaming a branch on its remote.

    /**
     * Renames {@code upstream}, which the local branch {@code branch} follows, to {@code branch}'s name on its remote,
     * as it is there: both or neither, and only while the new name is not taken there and {@code upstream} did not
     * move since it was fetched. {@code branch} then follows the renamed one; its own commits are not pushed.
     *
     * @return the command lines that were run, or why not: a {@link GitError.UpstreamNotRenamed} with why git failed,
     *     a {@link GitError.UpstreamNotOnRemote} when {@code upstream} is gone, and else why {@code branch} could not
     *     be made to follow the renamed one, which then happened
     */
    Either<GitFailure, List<ExecutedCommand>> renameUpstream(BranchName branch, RemoteBranch upstream);

    // What a pull request on GitHub changes, as GitHub shows it (ADR 55).

    /**
     * The files the pull request of {@code commits} changes: its head against the merge base of its head and its
     * base. Its commits are fetched first, from the remote of its repository, when the repository lacks either; what
     * they change is then read through {@link Diffs#pullRequestFileChanges}, which assumes that this ran first.
     */
    Either<GitError, List<CommitFile>> pullRequestFiles(PullRequestCommits commits);

    /**
     * A local branch, and the branch on the remote it is pushed to.
     */
    record Push(BranchName local, BranchName target) {}
}
