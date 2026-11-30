package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.RemoteRef;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Undoing the last move of HEAD, as the reflog records it (ADR 219): the reflog is read, and a dialog asks to confirm
 * what that undoes, asks how to reset back when it undoes a reset, or says why there is nothing to undo.
 */
public final class UndoUpdate {

    private UndoUpdate() {}

    public static Next update(Model model, UndoMsg msg) {
        return switch (msg) {
            case UndoMsg.Requested() -> requested(model);
            case UndoMsg.Planned(UndoPlan plan, UndoSummary summary) ->
                PopupUpdate.ask(
                        model,
                        plan.way() instanceof UndoPlan.Way.ChoosingReset
                                ? new UndoPopup.ChoosingReset(plan, summary)
                                : new UndoPopup.Confirming(plan, summary));
            case UndoMsg.Refused(UndoRefusal refusal) -> PopupUpdate.ask(model, new UndoPopup.Refused(refusal));
            case UndoMsg.ResetChosen(ResetMode mode) ->
                PopupUpdate.confirm(
                        model,
                        UndoPopup.ChoosingReset.class,
                        popup ->
                                Option.of(new UndoCmd(popup.plan(), popup.plan().move(mode))));
        };
    }

    /**
     * While an operation is unfinished, aborting it is its undo; otherwise the reflog is read.
     */
    private static Next requested(Model model) {
        boolean unfinished = model.repo()
                .status()
                .toOption()
                .exists(status -> status.inProgress().isDefined());
        return unfinished
                ? PopupUpdate.ask(model, new UndoPopup.Refused(new UndoRefusal.Unfinished()))
                : Next.of(model, new ReadUndo(target(model)));
    }

    /**
     * What the model knows of the branches that undo needs.
     */
    static UndoTarget target(Model model) {
        List<Branch> branches = model.repo().branches().toOption().getOrElse(List.empty());
        Option<Branch> current = model.repo().currentBranch();
        return new UndoTarget(
                branches.map(Branch::name).toSet(),
                current.map(Branch::name),
                current.flatMap(Branch::remoteUpstream)
                        .flatMap(upstream -> model.repo()
                                .remoteBranch(upstream)
                                .map(RemoteRef::tip)
                                .map(tip -> new UndoTarget.Upstream(upstream, tip))));
    }
}
