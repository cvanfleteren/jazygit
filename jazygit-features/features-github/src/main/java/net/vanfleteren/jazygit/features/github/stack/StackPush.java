package net.vanfleteren.jazygit.features.github.stack;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.gh.model.PullRequestDetails.State;
import net.vanfleteren.jazygit.core.gh.model.PullRequestStack;
import net.vanfleteren.jazygit.core.gh.model.StackId;
import net.vanfleteren.jazygit.core.git.branches.Remotes;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.features.github.GitHubError.StackRefusal;
import net.vanfleteren.jazygit.features.github.GitHubError.StackSubject;
import net.vanfleteren.jazygit.features.github.state.FromGitHub;
import net.vanfleteren.jazygit.features.github.state.GitHubState;
import net.vanfleteren.jazygit.kernel.state.Model;

/**
 * Where the open branches of a stack on GitHub are pushed (ADR 74): all to one remote, in one push, each to the
 * branch of its pull request there, which is not always its own name.
 *
 * @param stack    the number of the stack
 * @param remote   the remote its branches are all pushed to
 * @param branches its open branches, from the bottom up, each with the head of its pull request
 */
public record StackPush(StackId stack, RemoteName remote, List<Member> branches) {

    /**
     * Its local branches, from the bottom up.
     */
    public List<BranchName> local() {
        return branches.map(branch -> branch.branch().name());
    }

    /**
     * Each local branch with the branch on {@link #remote} it is pushed to.
     */
    public List<Remotes.Push> pushed() {
        return branches.map(branch -> new Remotes.Push(branch.branch().name(), branch.head()));
    }

    /**
     * Each local branch with the branch on {@link #remote} it is pushed to, as a remote branch.
     */
    public List<Target> targets() {
        return branches.map(branch -> new Target(branch.branch(), new RemoteBranch(remote, branch.head())));
    }

    /**
     * Pushing the open branches of {@code stack}, as {@code model} has them; or why not: a pull request of it has no
     * local branch or no known branch on GitHub, or they are not all pushed to the same remote.
     */
    public static Either<Refused, StackPush> of(Model model, PullRequestStack stack) {
        List<PullRequestStack.Entry> open =
                stack.entries().filter(entry -> entry.state() == State.OPEN).sortBy(PullRequestStack.Entry::position);
        Option<PullRequestStack.Entry> missing =
                open.find(entry -> checkedOut(model, entry).isEmpty());
        if (missing.isDefined()) {
            return Either.left(
                    new Refused(new StackSubject.OfPullRequest(missing.get().number()), StackRefusal.NOT_CHECKED_OUT));
        }
        Option<PullRequestStack.Entry> unnamed =
                open.find(entry -> entry.headBranch().isEmpty());
        if (unnamed.isDefined()) {
            return Either.left(
                    new Refused(new StackSubject.OfPullRequest(unnamed.get().number()), StackRefusal.UNKNOWN_BRANCH));
        }
        List<Member> branches = open.map(entry -> new Member(
                checkedOut(model, entry).get(),
                FromGitHub.branch(entry.headBranch().get())));
        Option<RemoteName> remote =
                branches.headOption().map(branch -> branch.branch().pushTarget().remote());
        Option<Branch> elsewhere = branches.map(Member::branch)
                .find(branch -> !remote.contains(branch.pushTarget().remote()));
        if (elsewhere.isDefined()) {
            return Either.left(
                    new Refused(new StackSubject.OfBranch(elsewhere.get().name()), StackRefusal.OTHER_REMOTE));
        }
        return Either.right(new StackPush(
                stack.number(),
                remote.getOrElse(() -> model.repo().baseRemote().getOrElse(RemoteBranch.DEFAULT_REMOTE)),
                branches));
    }

    /**
     * The local branch of {@code entry}, a pull request of a stack: the one whose pull request it is, by its upstream
     * or its name.
     */
    static Option<Branch> checkedOut(Model model, PullRequestStack.Entry entry) {
        return model.repo()
                .branches()
                .toOption()
                .getOrElse(List.empty())
                .find(branch -> model.part(GitHubState.PART)
                        .pullRequest(branch)
                        .exists(pr -> pr.number().equals(entry.number())));
    }

    /**
     * Why a stack is not pushed or rebased, naming the branch or pull request it is about.
     *
     * @param branch what of the stack it is about
     * @param why    why
     */
    public record Refused(StackSubject branch, StackRefusal why) {}

    /**
     * An open branch of the stack, with the head of its pull request: the branch on the remote it is pushed to.
     */
    public record Member(Branch branch, BranchName head) {}

    /**
     * An open branch of the stack, with the branch on the remote it is pushed to.
     */
    public record Target(Branch branch, RemoteBranch remote) {}
}
