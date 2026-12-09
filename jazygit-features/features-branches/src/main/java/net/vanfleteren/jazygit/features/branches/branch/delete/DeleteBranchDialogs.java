package net.vanfleteren.jazygit.features.branches.branch.delete;

import io.vavr.collection.List;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog.Choice;
import net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog;

/**
 * The popups of deleting a branch, local or remote.
 */
public final class DeleteBranchDialogs {

    /**
     * Asks where to delete a branch. The options that act on the remote only apply when the branch has a
     * remote branch that can be deleted, the ones that act locally when no other worktree has it checked out. The
     * one that removes that worktree first is only there when there is one that can be removed; when it is locked,
     * unlocking it is asked next.
     */
    public static final ChoiceDialog.Spec<DeleteBranchPopup> DELETE_BRANCH = new ChoiceDialog.Spec<>(
            "delete-branch",
            DeleteBranchPopup.class,
            popup -> Messages.get(
                    "branches.dialog.deleteBranch.title", popup.branch().value()),
            List.of(
                    new Choice<DeleteBranchPopup>(
                                    'd',
                                    "branches.dialog.deleteBranch.local",
                                    () -> new DeleteBranchMsg.Chosen(DeleteScope.LOCAL),
                                    DeleteBranchDialogs::localDeletable)
                            .withDetails("branches.dialog.deleteBranch.local.details"),
                    new Choice<DeleteBranchPopup>(
                                    'r',
                                    popup -> remoteLabel("branches.dialog.deleteBranch.remote", popup),
                                    () -> new DeleteBranchMsg.Chosen(DeleteScope.REMOTE),
                                    DeleteBranchDialogs::remoteDeletable)
                            .withDetails("branches.dialog.deleteBranch.remote.details"),
                    new Choice<DeleteBranchPopup>(
                                    'b',
                                    popup -> remoteLabel("branches.dialog.deleteBranch.both", popup),
                                    () -> new DeleteBranchMsg.Chosen(DeleteScope.BOTH),
                                    (model, popup) -> localDeletable(model, popup) && remoteDeletable(model, popup))
                            .withDetails("branches.dialog.deleteBranch.both.details"),
                    new Choice<DeleteBranchPopup>(
                                    'w',
                                    popup -> Messages.get(
                                            "branches.dialog.deleteBranch.withWorktree",
                                            popup.worktree().getOrElse("")),
                                    DeleteBranchMsg.WithWorktreeChosen::new,
                                    (model, popup) -> DeleteBranchUpdate.removableWorktree(model, popup.branch())
                                            .isDefined())
                            .shownWhen((model, popup) -> popup.worktree().isDefined())
                            .withDetails("branches.dialog.deleteBranch.withWorktree.details")));

    /**
     * Asks whether to unlock the locked worktree that has the branch checked out, to remove it and delete the
     * branch.
     */
    public static final ConfirmDialog.Spec<UnlockWorktreePopup> UNLOCK_WORKTREE = new ConfirmDialog.Spec<>(
            "unlock-worktree",
            UnlockWorktreePopup.class,
            popup -> Messages.get("branches.dialog.unlockWorktree.title", popup.name()),
            popup -> popup.reason().isBlank()
                    ? Messages.get(
                            "branches.dialog.unlockWorktree.message",
                            popup.location(),
                            popup.branch().value())
                    : Messages.get(
                            "branches.dialog.unlockWorktree.messageBecause",
                            popup.location(),
                            popup.branch().value(),
                            popup.reason()),
            DeleteBranchMsg.UnlockConfirmed::new);

    /**
     * Asks to confirm deleting a remote branch on its remote.
     */
    public static final ConfirmDialog.Spec<DeleteRemoteBranchPopup> DELETE_REMOTE_BRANCH = new ConfirmDialog.Spec<>(
            "delete-remote-branch",
            DeleteRemoteBranchPopup.class,
            popup -> Messages.get(
                    "branches.dialog.deleteRemoteBranch.title", popup.branch().shortName()),
            popup -> Messages.get(
                    "branches.dialog.deleteRemoteBranch.message", popup.branch().shortName()),
            DeleteBranchMsg.RemoteConfirmed::new);

    private DeleteBranchDialogs() {}

    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(
                PopupSlot.returningTo(Scopes.BRANCHES.pane(), new ChoiceDialog<>(DELETE_BRANCH, dispatch)),
                PopupSlot.returningTo(Scopes.BRANCHES.pane(), new ConfirmDialog<>(UNLOCK_WORKTREE, dispatch)),
                PopupSlot.returningTo(Scopes.BRANCHES.pane(), new ConfirmDialog<>(DELETE_REMOTE_BRANCH, dispatch)));
    }

    /**
     * The label of a choice that deletes on the remote: it names the remote branch, and says so when that has another
     * name than the local one (ADR 40).
     */
    private static String remoteLabel(String key, DeleteBranchPopup popup) {
        return Messages.get(
                popup.remoteNamedOtherwise() ? key + "OtherName" : key,
                popup.remote().shortName(),
                popup.branch().value());
    }

    private static boolean remoteDeletable(Model model, DeleteBranchPopup popup) {
        return DeleteBranchUpdate.remoteDeletable(model, popup.branch());
    }

    private static boolean localDeletable(Model model, DeleteBranchPopup popup) {
        return DeleteBranchUpdate.localDeletable(model, popup.branch());
    }
}
