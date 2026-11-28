package net.vanfleteren.jazygit.features.changes.commit.squash;

import static dev.tamboui.toolkit.Toolkit.stack;
import static dev.tamboui.toolkit.Toolkit.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.tui.event.KeyCode;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import java.util.ArrayList;
import java.util.function.Supplier;
import net.vanfleteren.jazygit.core.git.model.Fixtures;
import net.vanfleteren.jazygit.core.repo.Commit;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.features.changes.commit.PushedModels;
import net.vanfleteren.jazygit.kernel.state.*;
import net.vanfleteren.jazygit.kernel.state.popup.*;
import net.vanfleteren.jazygit.kernel.ui.RenderedText;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import org.junit.jupiter.api.Test;

/**
 * The popup asking to confirm squashing a commit into the one below it: Enter confirms, Escape cancels.
 */
class SquashDialogTest {

    private final java.util.List<Msg> dispatched = new ArrayList<>();
    private final net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog<SquashPopup> dialog =
            new net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog<>(SquashDialogs.SQUASH, dispatched::add);
    private final Model open = openModel();

    private static Model openModel() {
        Commit below = Fixtures.commit(new Sha("c1"), "Ada", "ada@example.com", Instant.EPOCH, "Below", "");
        Commit selected = Fixtures.commit(
                new Sha("c2"), "Ada", "ada@example.com", Instant.EPOCH, "Selected", "", List.of(new Sha("c1")));
        Model model = Update.update(TestModels.loaded(), TestModels.commitsLoaded(List.of(selected, below)))
                .model();
        return Update.update(model, new SquashMsg.Requested(selected.sha())).model();
    }

    @Test
    void enterConfirms() throws Exception {
        try (ToolkitTestRunner runner = start()) {
            SettledPilot.of(runner).press(KeyCode.ENTER);
            SettledPilot.of(runner).pause();
        }

        assertEquals(java.util.List.of(new PopupMsg.Confirmed(SquashPopup.class)), dispatched);
    }

    @Test
    void escapeCancels() throws Exception {
        try (ToolkitTestRunner runner = start()) {
            SettledPilot.of(runner).press(KeyCode.ESCAPE);
            SettledPilot.of(runner).pause();
        }

        assertEquals(java.util.List.of(new PopupMsg.Dismissed(SquashPopup.class)), dispatched);
    }

    @Test
    void showsTitleAndExplanation() throws Exception {
        try (ToolkitTestRunner runner = start()) {
            String screen = RenderedText.ofLarge(runner, this::view);
            org.junit.jupiter.api.Assertions.assertTrue(screen.contains("Squash commit"), screen);
            org.junit.jupiter.api.Assertions.assertTrue(
                    screen.contains("Are you sure you want to squash the selected commit"), screen);
            org.junit.jupiter.api.Assertions.assertTrue(screen.contains("the commit below?"), screen);
        }
    }

    // #722: squashing a pushed commit warns under the question, and Enter still squashes.
    @Test
    void aPushedCommitIsWarnedAboutUnderTheQuestion() throws Exception {
        SquashPopup asked = open.popup(SquashPopup.class).get();
        Model warned = open.withoutPopup(SquashPopup.class)
                .openPopup(new SquashPopup(asked.commit(), asked.into(), Option.of(PushedModels.warning(false))));
        Supplier<Element> view =
                () -> stack(text("background"), dialog.render(warned).get());

        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(view)) {
            SettledPilot.focus(runner, SquashDialogs.SQUASH.id());
            String screen = RenderedText.ofLarge(runner, view).replaceAll("[│\\s]+", " ");
            SettledPilot.of(runner).press(KeyCode.ENTER);
            SettledPilot.of(runner).pause();

            assertTrue(screen.contains("Are you sure you want to squash the selected commit"), screen);
            assertTrue(
                    screen.contains("This commit is already on origin/feature; the next push has to be a force push."),
                    screen);
        }
        assertEquals(java.util.List.of(new PopupMsg.Confirmed(SquashPopup.class)), dispatched);
    }

    @Test
    void closedModelShowsNoPopup() {
        assertTrue(dialog.render(TestModels.loaded()).isEmpty());
    }

    private ToolkitTestRunner start() throws Exception {
        assertTrue(open.popup(SquashPopup.class).isDefined());
        ToolkitTestRunner runner = ToolkitTestRunner.runTest(this::view);
        SettledPilot.focus(runner, SquashDialogs.SQUASH.id());
        RenderedText.of(runner, this::view);
        return runner;
    }

    private Element view() {
        return stack(text("background"), dialog.render(open).get());
    }
}
