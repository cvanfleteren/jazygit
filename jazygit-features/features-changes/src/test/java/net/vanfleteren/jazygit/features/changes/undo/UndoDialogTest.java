package net.vanfleteren.jazygit.features.changes.undo;

import static dev.tamboui.toolkit.Toolkit.stack;
import static dev.tamboui.toolkit.Toolkit.text;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.COMMIT_PLAN;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.RESET_PLAN;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.commit;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.summary;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import dev.tamboui.toolkit.element.Element;
import io.vavr.collection.List;
import java.util.ArrayList;
import java.util.function.Supplier;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.Action;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlan.Way;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.ui.RenderedText;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog;
import net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog;
import org.junit.jupiter.api.Test;

/**
 * The dialogs of undo say what it undoes and changes, ask how to reset back, or say why there is nothing to undo (ADR
 * 219).
 */
class UndoDialogTest {

    private final java.util.List<Msg> dispatched = new ArrayList<>();

    @Test
    void theConfirmationNamesWhatIsUndoneWhereTheBranchGoesAndTheCommitsItTakesOff() throws Exception {
        UndoSummary summary = summary(
                List.of(commit("aaaaaaa", "Fix the typo"), commit("1111111", "Two"), commit("2222222", "Three")),
                8,
                List.of(commit("9999999", "Dropped")),
                0);

        String screen = confirmation(new UndoPopup.Confirming(COMMIT_PLAN, summary));

        assertTrue(screen.contains("Undo commit: Fix the typo"), screen);
        assertTrue(screen.contains("main: aaaaaaa → bbbbbbb"), screen);
        assertTrue(screen.contains("Takes off 8 commits:"), screen);
        assertTrue(screen.contains("1111111 Two"), screen);
        assertTrue(screen.contains("and 5 more"), screen);
        assertTrue(screen.contains("Brings back 1 commit:"), screen);
        assertTrue(screen.contains("9999999 Dropped"), screen);
        assertTrue(screen.contains("The changes in between stay staged."), screen);
        assertFalse(screen.contains("already on"), screen);
    }

    @Test
    void theConfirmationWarnsWhenTheCommitsTakenOffArePushed() throws Exception {
        String screen = confirmation(new UndoPopup.Confirming(
                COMMIT_PLAN, summary(List.of(commit("aaaaaaa", "Fix the typo")), 1, List.empty(), 1)));

        assertTrue(screen.contains("1 of them is already on origin/main"), screen);
    }

    @Test
    void undoingACheckoutSaysWhatIsCheckedOutAgain() throws Exception {
        UndoPlan checkout = new UndoPlan(
                UndoFixtures.entry(
                        0, "aaaaaaa", "checkout: moving from feature to main", new Action.Checkout("feature", "main")),
                UndoFixtures.entry(
                        0, "aaaaaaa", "checkout: moving from feature to main", new Action.Checkout("feature", "main")),
                UndoFixtures.BEFORE,
                new Way.Moving(new HeadMove.ToBranch(new BranchName("feature"))));

        String screen = confirmation(new UndoPopup.Confirming(checkout, summary(List.empty(), 0, List.empty(), 0)));

        assertTrue(screen.contains("Undo checkout: feature → main"), screen);
        assertTrue(screen.contains("Checks feature out again."), screen);
    }

    @Test
    void undoingAResetAsksHowToResetBack() throws Exception {
        String screen = render(this::resetView);

        assertTrue(screen.contains("Undo reset"), screen);
        assertTrue(screen.contains("(m) Mixed: keep changes, unstaged"), screen);
        assertTrue(screen.contains("(s) Soft: keep changes, staged"), screen);
        assertTrue(screen.contains("(k) Keep: move the files, keep your changes"), screen);
        assertEquals(List.of(new UndoMsg.ResetChosen(ResetMode.MIXED)), pressing('m'));
        assertEquals(List.of(new UndoMsg.ResetChosen(ResetMode.SOFT)), pressing('s'));
        assertEquals(List.of(new UndoMsg.ResetChosen(ResetMode.KEEP)), pressing('k'));
    }

    @Test
    void aRefusalSaysWhy() throws Exception {
        ConfirmDialog<UndoPopup.Refused> dialog = new ConfirmDialog<>(UndoDialogs.REFUSED, dispatched::add);
        Model refused = TestModels.loaded().openPopup(new UndoPopup.Refused(new UndoRefusal.Unfinished()));

        String screen =
                render(() -> stack(text("background"), dialog.render(refused).get()));

        assertTrue(screen.contains("Nothing to undo"), screen);
        assertTrue(screen.contains("An operation is unfinished: abort it to undo it."), screen);
        assertTrue(screen.contains("(enter/esc) close"), screen);
    }

    private String confirmation(UndoPopup.Confirming popup) throws Exception {
        ConfirmDialog<UndoPopup.Confirming> dialog = new ConfirmDialog<>(UndoDialogs.CONFIRM, dispatched::add);
        Model asking = TestModels.loaded().openPopup(popup);
        return render(() -> stack(text("background"), dialog.render(asking).get()));
    }

    private Element resetView() {
        ChoiceDialog<UndoPopup.ChoosingReset> dialog = new ChoiceDialog<>(UndoDialogs.RESET, dispatched::add);
        Model asking = TestModels.loaded()
                .openPopup(new UndoPopup.ChoosingReset(RESET_PLAN, summary(List.empty(), 0, List.empty(), 0)));
        return stack(text("background"), dialog.render(asking).get());
    }

    private List<Msg> pressing(char key) throws Exception {
        dispatched.clear();
        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(this::resetView)) {
            SettledPilot.focus(runner, UndoDialogs.RESET.id());
            RenderedText.of(runner, this::resetView);
            SettledPilot.of(runner).press(key);
            SettledPilot.of(runner).pause();
        }
        return List.ofAll(dispatched);
    }

    private static String render(Supplier<Element> view) throws Exception {
        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(view::get)) {
            return RenderedText.ofLarge(runner, view::get);
        }
    }
}
