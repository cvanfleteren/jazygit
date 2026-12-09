package net.vanfleteren.jazygit.features.chrome.help;

import static dev.tamboui.toolkit.Toolkit.stack;
import static dev.tamboui.toolkit.Toolkit.text;
import static org.junit.jupiter.api.Assertions.*;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyModifiers;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.ArrayList;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.features.branches.branch.checkout.CheckoutMsg;
import net.vanfleteren.jazygit.features.branches.branch.delete.DeleteBranchMsg;
import net.vanfleteren.jazygit.features.branches.branch.push.PushMsg;
import net.vanfleteren.jazygit.features.branches.repos.RecentReposMsg;
import net.vanfleteren.jazygit.features.chrome.settings.SettingsPanelMsg;
import net.vanfleteren.jazygit.kernel.state.CursorFeedback;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.popup.PopupMsg;
import net.vanfleteren.jazygit.kernel.ui.RenderedText;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import org.junit.jupiter.api.Test;

/**
 * The popup listing the keys of a panel: Enter or the key itself runs one, Escape or ? closes it.
 */
class HelpDialogTest {

    private static final BranchName FEATURE = new BranchName("feature");

    private final java.util.List<Msg> dispatched = new ArrayList<>();

    private final CursorFeedback cursor = new CursorFeedback(dispatched::add);

    private final HelpDialog dialog = new HelpDialog(cursor);

    private static Model open(String topic) {
        return open(topic, Option.none());
    }

    /**
     * The help of {@code topic}, opened with {@code selection} selected in the panel.
     */
    private static <S> Model open(Keymap.Scope<S> scope, Option<S> selection) {
        return open(scope.id(), Option.of(Keymap.standard().actions(scope, selection)));
    }

    private static Model open(String topic, Option<List<Option<Msg>>> actions) {
        return Update.update(TestModels.loaded(), new HelpMsg.Requested(topic, actions.getOrElse(List.empty())))
                .model();
    }

    private static Model onFeature() {
        return open(Scopes.BRANCHES, Option.of(FEATURE));
    }

    @Test
    void listsTheKeysOfTheFilesPanel() throws Exception {
        String screen = screen(Scopes.FILES.id());
        assertTrue(screen.contains("Keybindings: Files"), screen);
        assertTrue(screen.contains("       space Stage/unstage"), screen);
        assertTrue(screen.contains("           c Commit…"), screen);
        assertTrue(screen.contains("           A Amend last commit…"), screen);
    }

    @Test
    void onlyAKeyThatAsksSomethingFirstEndsInAnEllipsis() throws Exception {
        List<String> lines = List.of(screen(Scopes.FILES.id()).split("\n"));
        assertTrue(lines.find(line -> line.contains("s Stash changes")).get().contains("Stash changes…"));
        assertFalse(
                lines.find(line -> line.contains("space Stage/unstage")).get().contains("…"));
    }

    @Test
    void listsTheKeysOfTheBranchesPanel() throws Exception {
        String screen = screen(Scopes.BRANCHES.id());
        assertTrue(screen.contains("       space Check out branch"), screen);
        assertTrue(screen.contains("           n New branch…"), screen);
        assertTrue(screen.contains("           d Delete branch…"), screen);
    }

    @Test
    void listsTheKeysOfTheCommitsPanel() throws Exception {
        assertTrue(screen(Scopes.COMMITS.id()).contains("           r Reword commit…"));
    }

    @Test
    void listsCheckingOutACommitAsDetached() throws Exception {
        String screen = screen(Scopes.COMMITS.id());
        assertTrue(screen.contains("       space Check out commit (detached)"), screen);
    }

    @Test
    void theKeysThatMoveAreListedApartBetweenThoseThatActAndTheGlobalOnes() throws Exception {
        List<String> lines = List.of(screen(Scopes.FILES.id()).split("\n"));
        int stage = lines.indexWhere(line -> line.contains("space Stage/unstage"));
        int navigation = lines.indexWhere(line -> line.contains("Navigation"));
        int arrows = lines.indexWhere(line -> line.contains("↑/↓ Move to the row above or below"));
        int directory = lines.indexWhere(line -> line.contains("←/→ Close or open the directory"));
        int nextFile = lines.indexWhere(line -> line.contains("J Go to the next file"));
        int global = lines.indexWhere(line -> line.contains("Global"));

        assertTrue(0 <= stage && stage < navigation, lines.mkString("\n"));
        // The moves the tree takes itself first, then those of the keymap.
        assertTrue(navigation < arrows && arrows < directory && directory < nextFile, lines.mkString("\n"));
        assertTrue(nextFile < global, lines.mkString("\n"));
        assertEquals(1, lines.count(line -> line.contains("J Go to the next file")), lines.mkString("\n"));
    }

    @Test
    void theContentPanelListsItsVimKeysAmongTheMoves() throws Exception {
        List<String> lines = List.of(screen(Scopes.DIFF.id()).split("\n"));
        int navigation = lines.indexWhere(line -> line.contains("Navigation"));

        assertTrue(lines.indexWhere(line -> line.contains("j/k Move the cursor of a rich diff")) > navigation);
        assertTrue(lines.indexWhere(line -> line.contains("←/→ h/l Scroll sideways")) > navigation);
        assertTrue(lines.indexWhere(line -> line.contains(": Go to a line")) > navigation);
    }

    @Test
    void everyPanelListsTheGlobalKeysAfterItsOwn() throws Exception {
        for (String scope : List.of(Scopes.FILES.id(), Scopes.BRANCHES.id(), Scopes.COMMITS.id(), Scopes.STASH.id())) {
            String screen = screen(scope);
            assertTrue(screen.contains("Global"), screen);
            // ? is the first global key listed, as it was before the features brought their own.
            List<String> lines = List.of(screen.split("\n"));
            int global = lines.indexWhere(line -> line.contains("Global"));
            assertTrue(lines.get(global + 1).contains("? Show the keys of the panel"), screen);
        }
    }

    @Test
    void escapeAndQuestionMarkClose() throws Exception {
        assertEquals(
                List.of(new PopupMsg.Dismissed(HelpPopup.class)),
                press(r -> SettledPilot.of(r).press(KeyCode.ESCAPE)));
        assertEquals(
                List.of(new PopupMsg.Dismissed(HelpPopup.class)),
                press(r -> SettledPilot.of(r).press('?')));
    }

    @Test
    void enterRunsTheHighlightedKeyStartingAtTheFirst() throws Exception {
        assertEquals(
                List.of(new HelpMsg.Chosen(new CheckoutMsg.Requested(FEATURE))),
                press(onFeature(), r -> SettledPilot.of(r).press(KeyCode.ENTER)));
        assertEquals(List.of(new HelpMsg.Chosen(new PushMsg.Requested(FEATURE))), press(onFeature(), r -> {
            SettledPilot.of(r).press(KeyCode.DOWN);
            SettledPilot.of(r).press(KeyCode.ENTER);
        }));
    }

    @Test
    void theArrowsSkipTheHeadingsAndStopAtTheEnds() throws Exception {
        // The keys the help can run: all but the moves the list takes itself, which it lists as text.
        int panelKeys = Keymap.standard()
                .bindings(Scopes.BRANCHES.id())
                .count(binding -> binding.kind() != Keymap.Binding.Kind.LISTED);
        // Past the panel keys, the legend, the moves and the headings, to the global key ctrl+r.
        int ctrlR =
                Keymap.standard().globals().indexWhere(global -> global.label().equals("ctrl+r"));
        assertEquals(List.of(new HelpMsg.Chosen(new RecentReposMsg.Requested())), press(onFeature(), r -> {
            for (int i = 0; i < panelKeys + ctrlR; i++) {
                SettledPilot.of(r).press(KeyCode.DOWN);
            }
            SettledPilot.of(r).press(KeyCode.ENTER);
        }));
        assertEquals(List.of(new HelpMsg.Chosen(new CheckoutMsg.Requested(FEATURE))), press(onFeature(), r -> {
            SettledPilot.of(r).press(KeyCode.UP);
            SettledPilot.of(r).press(KeyCode.ENTER);
        }));
    }

    @Test
    void pressingAKeyRunsIt() throws Exception {
        assertEquals(
                List.of(new HelpMsg.Chosen(new DeleteBranchMsg.Requested(FEATURE))),
                press(onFeature(), r -> SettledPilot.of(r).press('d')));
        assertEquals(
                List.of(new HelpMsg.Chosen(new SettingsPanelMsg.Requested())),
                press(onFeature(), r -> SettledPilot.of(r).press('s', KeyModifiers.CTRL)));
    }

    @Test
    void aGlobalKeyWithCtrlIsNotThePanelKeyWithout() throws Exception {
        // The branches panel has r, for rebase.
        assertEquals(
                List.of(new HelpMsg.Chosen(new RecentReposMsg.Requested())),
                press(onFeature(), r -> SettledPilot.of(r).press('r', KeyModifiers.CTRL)));
    }

    @Test
    void theGlobalKeysRunToo() throws Exception {
        // The keys the help can run: all but the moves the list takes itself, which it lists as text.
        int panelKeys = Keymap.standard()
                .bindings(Scopes.BRANCHES.id())
                .count(binding -> binding.kind() != Keymap.Binding.Kind.LISTED);
        int questionMark =
                Keymap.standard().globals().indexWhere(global -> global.label().equals("?"));
        assertEquals(List.of(new HelpMsg.Chosen(new PopupMsg.Dismissed(HelpPopup.class))), press(onFeature(), r -> {
            for (int i = 0; i < panelKeys + questionMark; i++) {
                SettledPilot.of(r).press(KeyCode.DOWN);
            }
            SettledPilot.of(r).press(KeyCode.ENTER);
        }));
        // Quitting goes to the app as is.
        assertEquals(
                List.of(new Msg.Quit()),
                press(onFeature(), r -> SettledPilot.of(r).press('q')));
    }

    @Test
    void aKeyThatNeedsASelectionDoesNothingWithout() throws Exception {
        Model none = open(Scopes.BRANCHES, Option.none());
        assertEquals(List.empty(), press(none, r -> SettledPilot.of(r).press(KeyCode.ENTER)));
        assertEquals(List.empty(), press(none, r -> SettledPilot.of(r).press('d')));
    }

    @Test
    void theDetailsOfTheHighlightedKeyShowUnderThePopup() throws Exception {
        Model open = onFeature();
        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(() -> view(open))) {
            SettledPilot.focus(runner, HelpDialog.ID);
            String checkout = RenderedText.ofTall(runner, () -> view(open));
            assertTrue(checkout.contains("Switches to the selected branch."), checkout);

            SettledPilot.of(runner).press(KeyCode.DOWN);
            SettledPilot.of(runner).pause();
            String push = RenderedText.ofTall(runner, () -> view(open));
            assertFalse(push.contains("Switches to the selected branch."), push);
            // The popup stays where it was.
            assertEquals(
                    checkout.lines()
                            .filter(line -> line.contains("Keybindings"))
                            .toList(),
                    push.lines().filter(line -> line.contains("Keybindings")).toList());
        }
    }

    @Test
    void closedModelShowsNoPopup() {
        assertTrue(dialog.render(cursor.on(TestModels.loaded())).isEmpty());
    }

    private List<Msg> press(java.util.function.Consumer<ToolkitTestRunner> keys) throws Exception {
        return press(open(Scopes.FILES.id()), keys);
    }

    private List<Msg> press(Model open, java.util.function.Consumer<ToolkitTestRunner> keys) throws Exception {
        dispatched.clear();
        // Closed in between, which the model forgets where the user was in, so it starts at the top again.
        cursor.reset();
        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(() -> view(open))) {
            SettledPilot.focus(runner, HelpDialog.ID);
            RenderedText.of(runner, () -> view(open));
            keys.accept(runner);
            SettledPilot.of(runner).pause();
        }
        return List.ofAll(dispatched);
    }

    private String screen(String topic) throws Exception {
        Model open = open(topic);
        try (ToolkitTestRunner runner = ToolkitTestRunner.runTest(() -> view(open))) {
            // The keys of the diff, their moves and the global keys take more than the 44 lines of ofTall.
            return RenderedText.ofSize(runner, () -> view(open), 100, 80);
        }
    }

    private Element view(Model model) {
        return stack(text("background"), dialog.render(cursor.on(model)).get());
    }
}
