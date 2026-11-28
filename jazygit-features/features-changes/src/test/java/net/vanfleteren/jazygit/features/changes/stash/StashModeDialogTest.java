package net.vanfleteren.jazygit.features.changes.stash;

import static dev.tamboui.toolkit.Toolkit.stack;
import static dev.tamboui.toolkit.Toolkit.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import dev.tamboui.toolkit.element.Element;
import io.vavr.collection.List;
import java.util.ArrayList;
import net.vanfleteren.jazygit.core.git.model.StashMode;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.ui.RenderedText;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog;
import org.junit.jupiter.api.Test;

/**
 * The popup asking which of the changes to stash: all of them, all but keeping the staged ones, or only the staged
 * or only the unstaged ones.
 */
class StashModeDialogTest {

    private final java.util.List<Msg> dispatched = new ArrayList<>();
    private final ChoiceDialog<StashModePopup> dialog = new ChoiceDialog<>(StashDialogs.MODE, dispatched::add);

    @Test
    void offersEveryWayToStashAndTellsWhatTheHighlightedOneDoes() throws Exception {
        String screen = render(new StashModePopup(true, true));

        assertTrue(screen.contains("Stash"), screen);
        assertTrue(screen.contains("(a) Stash all changes"), screen);
        assertTrue(screen.contains("(k) Stash all changes, keep staged"), screen);
        assertTrue(screen.contains("(s) Stash staged changes"), screen);
        assertTrue(screen.contains("(u) Stash unstaged changes"), screen);
        assertTrue(screen.contains("Stashes the staged and unstaged changes"), screen);
    }

    @Test
    void theKeysChooseWhatThereIsToStash() throws Exception {
        assertEquals(
                List.of(
                        new StashMsg.ModeChosen(StashMode.ALL),
                        new StashMsg.ModeChosen(StashMode.KEEP_STAGED),
                        new StashMsg.ModeChosen(StashMode.STAGED_ONLY),
                        new StashMsg.ModeChosen(StashMode.UNSTAGED_ONLY)),
                pressed(new StashModePopup(true, true), 'a', 'k', 's', 'u'));
    }

    @Test
    void withNothingStagedTheStagedChoicesStayButAreNotChosenAndTellWhy() throws Exception {
        StashModePopup popup = new StashModePopup(false, true);

        String screen = render(popup);
        assertTrue(screen.contains("(k) Stash all changes, keep staged"), screen);
        assertTrue(screen.contains("(s) Stash staged changes"), screen);
        assertEquals(List.of(new StashMsg.ModeChosen(StashMode.UNSTAGED_ONLY)), pressed(popup, 'k', 's', 'u'));
        assertEquals(List.of("Nothing is staged.", "Nothing is staged."), details(popup, 'k', 's'));
    }

    @Test
    void withNoUnstagedChangeToATrackedFileStashingThemIsNotChosenAndTellsWhy() throws Exception {
        StashModePopup popup = new StashModePopup(true, false);

        assertEquals(List.of(), pressed(popup, 'u'));
        assertEquals(List.of("No tracked file has unstaged changes."), details(popup, 'u'));
    }

    private static List<String> details(StashModePopup popup, char... keys) {
        return List.ofAll(new String(keys).chars().boxed())
                .map(key -> StashDialogs.MODE
                        .choices()
                        .find(choice -> choice.key() == key)
                        .flatMap(ChoiceDialog.Choice::details)
                        .get()
                        .apply(popup));
    }

    private List<Msg> pressed(StashModePopup popup, char... keys) throws Exception {
        dispatched.clear();
        Model open = TestModels.loaded().openPopup(popup);
        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(() -> view(open))) {
            SettledPilot.focus(runner, StashDialogs.MODE.id());
            RenderedText.of(runner, () -> view(open));
            for (char key : keys) {
                SettledPilot.of(runner).press(key);
            }
            SettledPilot.of(runner).pause();
        }
        return List.ofAll(dispatched);
    }

    private String render(StashModePopup popup) throws Exception {
        Model open = TestModels.loaded().openPopup(popup);
        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(() -> view(open))) {
            return RenderedText.ofLarge(runner, () -> view(open));
        }
    }

    private Element view(Model model) {
        return stack(text("background"), dialog.render(model).get());
    }
}
