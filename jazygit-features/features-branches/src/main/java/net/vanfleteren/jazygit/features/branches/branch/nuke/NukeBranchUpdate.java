package net.vanfleteren.jazygit.features.branches.branch.nuke;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.Worktree;
import net.vanfleteren.jazygit.features.branches.branch.BranchError;
import net.vanfleteren.jazygit.features.branches.branch.nuke.NukeBranchMsg.Confirmed;
import net.vanfleteren.jazygit.features.branches.branch.nuke.NukeBranchMsg.NotAllNuked;
import net.vanfleteren.jazygit.features.branches.branch.nuke.NukeBranchMsg.Requested;
import net.vanfleteren.jazygit.features.branches.worktree.WorktreeError;
import net.vanfleteren.jazygit.kernel.state.AppError;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.RereadUpdate;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.operation.OperationUpdate;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Nuking a branch (ADR 43): deleting it, the other worktree that has it checked out and its remote branch, after one
 * confirmation.
 */
public final class NukeBranchUpdate {

    private NukeBranchUpdate() {}

    public static Next update(Model model, NukeBranchMsg msg) {
        return switch (msg) {
            case Requested(BranchName branch) -> requested(model, branch);
            // Nothing starts when the branch, its worktree or its remote branch changed since the dialog named them.
            case Confirmed() ->
                PopupUpdate.confirm(
                        model,
                        NukeBranchPopup.class,
                        popup -> popup(model, popup.branch())
                                .map(NukeBranchPopup::cmd)
                                .filter(popup.cmd()::equals));
            case NotAllNuked(NukeBranchCmd cmd, var commands, var left, var failures) ->
                RereadUpdate.refresh(OperationUpdate.done(model, cmd, commands)
                        .fail(new BranchError.NotAllNuked(cmd.branch(), left, failures)));
        };
    }

    /**
     * A branch that can never be nuked is refused with why; one that can, but not now, as an operation runs on it or
     * on its remote branch, is not asked about.
     */
    private static Next requested(Model model, BranchName name) {
        return model.repo()
                .branch(name)
                .flatMap(branch -> refused(model, branch))
                .map(error -> Next.of(model.fail(error)))
                .getOrElse(() -> PopupUpdate.ask(model, popup(model, name)));
    }

    /**
     * Why {@code branch} cannot be nuked, if it cannot: it is the default branch, or it is checked out in the
     * worktree shown or in the main worktree, which cannot be removed.
     */
    private static Option<AppError> refused(Model model, Branch branch) {
        return Option.<AppError>when(
                        branch.isDefault(), () -> new BranchError.DefaultBranch(new BranchRef.Local(branch.name())))
                .orElse(() -> Option.when(branch.current(), () -> model.repo().currentWorktree())
                        .flatMap(shown -> shown)
                        .map(shown -> new WorktreeError.ShownWorktreeNotRemovable(shown.name())))
                .orElse(() -> otherWorktree(model, branch)
                        .filter(Worktree::main)
                        .map(main -> new WorktreeError.MainWorktreeNotRemovable(main.name())));
    }

    /**
     * What nuking {@code name} would delete, as the dialog asks about it: none when it cannot be nuked now. That is
     * a known branch that is not checked out here, nor the default one, that no operation runs on, nor on its remote
     * branch, and whose other worktree, if it has one, is known and not the main one.
     */
    private static Option<NukeBranchPopup> popup(Model model, BranchName name) {
        return model.idleBranch(name)
                .filter(branch -> !branch.current() && refused(model, branch).isEmpty())
                .filter(branch -> remote(model, branch)
                        .forAll(target -> !model.jobs().busy().containsKey(new BranchRef.Remote(target))))
                .filter(branch -> otherWorktreeKnown(model, branch))
                .map(branch -> new NukeBranchPopup(name, remote(model, branch), otherWorktree(model, branch)));
    }

    /**
     * The other worktree that has {@code branch} checked out, if one does and it is known.
     */
    private static Option<Worktree> otherWorktree(Model model, Branch branch) {
        return branch.worktreeLocation().flatMap(location -> model.repo().worktree(location));
    }

    /**
     * Whether the other worktree that has {@code branch} checked out, if one does, is known.
     */
    private static boolean otherWorktreeKnown(Model model, Branch branch) {
        return branch.worktreeLocation()
                .forAll(location -> model.repo().worktree(location).isDefined());
    }

    /**
     * The remote branch that goes with {@code branch}: where it is pushed, when that is on the base remote or on the
     * remote the branch is pushed to without an upstream (the fork of a fork checkout), has its own name and exists.
     * Another one is left alone: one of another name, like the {@code origin/main} a branch was made from, or one on
     * another remote, which may be that remote's default branch.
     */
    private static Option<RemoteBranch> remote(Model model, Branch branch) {
        return Option.when(branch.hasRemote(), branch::pushTarget)
                .filter(target -> (model.repo().baseRemote().contains(target.remote())
                                || branch.pushRemote().contains(target.remote()))
                        && target.branch().equals(branch.name()));
    }
}
