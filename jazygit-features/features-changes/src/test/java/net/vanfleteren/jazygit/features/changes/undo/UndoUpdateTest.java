package net.vanfleteren.jazygit.features.changes.undo;

import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.COMMIT_PLAN;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.RESET_PLAN;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.summary;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.RepoStatus;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.Head;
import net.vanfleteren.jazygit.core.repo.InProgress;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.load.LoadMsg;
import net.vanfleteren.jazygit.kernel.state.popup.PopupMsg;
import org.junit.jupiter.api.Test;

/**
 * Asking to undo reads the reflog, and a dialog then asks to confirm, asks how to reset back, or says why there is
 * nothing to undo (ADR 219).
 */
class UndoUpdateTest {

    private static final UndoSummary SUMMARY = summary(List.empty(), 1, List.empty(), 0);

    @Test
    void askingReadsTheReflogWithTheBranchesTheModelKnows() {
        Next next = Update.update(TestModels.loaded(), new UndoMsg.Requested());

        assertEquals(
                List.of(new ReadUndo(new UndoTarget(
                        HashSet.of(new BranchName("main"), new BranchName("feature")),
                        Option.of(new BranchName("main")),
                        Option.none()))),
                next.cmds());
    }

    @Test
    void whileAnOperationIsUnfinishedItIsRefusedWithoutReading() {
        RepoStatus stopped = new RepoStatus(
                Head.onBranch(new BranchName("main"), new Sha("aaaa")),
                List.empty(),
                Option.of(new InProgress.CherryPicking(new Sha("ffff"))),
                List.empty(),
                Option.none());
        Model model = Update.update(TestModels.loaded(), new LoadMsg.StatusLoaded(stopped))
                .model();

        Next next = Update.update(model, new UndoMsg.Requested());

        assertEquals(List.empty(), next.cmds());
        assertEquals(
                Option.of(new UndoPopup.Refused(new UndoRefusal.Unfinished())),
                next.model().popup(UndoPopup.Refused.class));
    }

    @Test
    void aPlanIsConfirmedAndAResetUndoneIsChosen() {
        assertEquals(
                Option.of(new UndoPopup.Confirming(COMMIT_PLAN, SUMMARY)),
                Update.update(TestModels.loaded(), new UndoMsg.Planned(COMMIT_PLAN, SUMMARY))
                        .model()
                        .popup(UndoPopup.Confirming.class));
        assertEquals(
                Option.of(new UndoPopup.ChoosingReset(RESET_PLAN, SUMMARY)),
                Update.update(TestModels.loaded(), new UndoMsg.Planned(RESET_PLAN, SUMMARY))
                        .model()
                        .popup(UndoPopup.ChoosingReset.class));
    }

    @Test
    void aRefusalIsSaid() {
        assertEquals(
                Option.of(new UndoPopup.Refused(new UndoRefusal.FirstCommit())),
                Update.update(TestModels.loaded(), new UndoMsg.Refused(new UndoRefusal.FirstCommit()))
                        .model()
                        .popup(UndoPopup.Refused.class));
    }

    @Test
    void confirmingUndoes() {
        Model asked = Update.update(TestModels.loaded(), new UndoMsg.Planned(COMMIT_PLAN, SUMMARY))
                .model();

        Next next = Update.update(asked, new PopupMsg.Confirmed(UndoPopup.Confirming.class));

        assertEquals(Option.none(), next.model().popup(UndoPopup.Confirming.class));
        assertEquals(
                new UndoCmd(COMMIT_PLAN, new HeadMove.Reset(COMMIT_PLAN.before().sha(), ResetMode.SOFT)),
                next.cmds().head());
    }

    @Test
    void choosingHowToResetBackUndoesThatWay() {
        Model asked = Update.update(TestModels.loaded(), new UndoMsg.Planned(RESET_PLAN, SUMMARY))
                .model();

        Next next = Update.update(asked, new UndoMsg.ResetChosen(ResetMode.MIXED));

        assertEquals(Option.none(), next.model().popup(UndoPopup.ChoosingReset.class));
        assertEquals(
                new UndoCmd(RESET_PLAN, new HeadMove.Reset(RESET_PLAN.before().sha(), ResetMode.MIXED)),
                next.cmds().head());
    }
}
