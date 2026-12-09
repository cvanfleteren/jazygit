package net.vanfleteren.jazygit.app;

import static net.vanfleteren.jazygit.app.TestApp.SIZE;
import static net.vanfleteren.jazygit.app.TestApp.awaitModel;
import static net.vanfleteren.jazygit.app.TestApp.focusedId;
import static net.vanfleteren.jazygit.app.TestApp.onRenderThread;
import static net.vanfleteren.jazygit.app.TestApp.tickless;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.layout.Rect;
import dev.tamboui.toolkit.app.ToolkitTestRunner;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyModifiers;
import dev.tamboui.tui.event.MouseButton;
import dev.tamboui.tui.pilot.Pilot;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.branches.Branches;
import net.vanfleteren.jazygit.core.git.branches.Remotes;
import net.vanfleteren.jazygit.core.git.branches.StubBranches;
import net.vanfleteren.jazygit.core.git.branches.StubRemotes;
import net.vanfleteren.jazygit.core.git.model.Fixtures;
import net.vanfleteren.jazygit.core.git.model.PullMode;
import net.vanfleteren.jazygit.core.git.model.SampleData;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Upstream;
import net.vanfleteren.jazygit.features.branches.panes.branches.BranchesPanel;
import net.vanfleteren.jazygit.features.changes.panes.commits.CommitsPanel;
import net.vanfleteren.jazygit.features.changes.panes.files.FilesPanel;
import net.vanfleteren.jazygit.features.chrome.help.HelpDialog;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.view.Preview;
import net.vanfleteren.jazygit.kernel.toolkit.text.TimeText;
import net.vanfleteren.jazygit.kernel.ui.CommandLogPanel;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import org.junit.jupiter.api.Test;

/**
 * The view reports back what the widgets know after a frame, and nothing once the model agrees with them; and what
 * the model does not know, like the focus and the spinners, still gets drawn without ticks.
 */
class JazygitAppReportsTest {

    private static final Duration QUIET = Duration.ofMillis(300);

    private static final Duration SPINNING = Duration.ofSeconds(1);

    private static final BranchName MAIN = new BranchName("main");

    private final List<Sha> commits = SampleData.headLog().get().map(commit -> commit.sha());

    @Test
    void theHighlightedCommitIsReportedAfterTheFrameAndThenNothing() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));

            SettledPilot.of(testRunner, app.drawnAt::size).press(KeyCode.DOWN);

            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(1)));
            assertEquals(List.empty(), onRenderThread(testRunner, app::reports));
        } finally {
            app.onStop();
        }
    }

    @Test
    void aClickOnAPaneWithoutTheFocusGivesItTheFocusAndHighlightsTheRowClickedOn() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            Rect list = pilot.findElement(CommitsPanel.ID);

            // The second commit.
            pilot.mousePress(MouseButton.LEFT, list.left() + 3, list.top() + 1);

            assertEquals(CommitsPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(1)));

            // The branches: the files pane lists the files of the commit highlighted now, which may be none (ADR 141).
            Rect branches = pilot.findElement(Scopes.BRANCHES.id());
            pilot.mousePress(MouseButton.LEFT, branches.left() + 3, branches.top());

            assertEquals(Scopes.BRANCHES.id(), onRenderThread(testRunner, () -> focusedId(testRunner)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void aClickOnNothingLeavesTheFocusWhereItWas() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);

            // The fetch line, which takes no focus.
            pilot.mousePress(MouseButton.LEFT, 150, SIZE.height() - 1);
            pilot.pause();

            assertEquals(CommitsPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
            pilot.press(KeyCode.DOWN);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(1)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void atGivesTheCommandLogTheFocus() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            int before = pilot.findElement(CommandLogPanel.ID).height();

            pilot.press('@');
            pilot.pause();

            assertEquals(CommandLogPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
            // Empty, it is as tall as without the focus: there is nothing more to show.
            assertEquals(before, pilot.findElement(CommandLogPanel.ID).height());
        } finally {
            app.onStop();
        }
    }

    @Test
    void aPopupOpenedFromTheCommandLogGivesItTheFocusBack() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press('@');
            pilot.pause();

            // The settings, a popup a global key opens wherever the focus is.
            pilot.press('s', KeyModifiers.CTRL);
            awaitModel(testRunner, app, model -> model.popup().isDefined());
            pilot.press(KeyCode.ESCAPE);
            awaitModel(testRunner, app, model -> model.popup().isEmpty());
            pilot.pause();

            assertEquals(CommandLogPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
            // The model still knows the pane, which Escape in the log gives the focus back to.
            pilot.press(KeyCode.ESCAPE);
            pilot.pause();
            assertEquals(CommitsPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void atChosenInTheHelpGivesTheCommandLogTheFocusOnceTheHelpIsClosed() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press('?');
            awaitModel(testRunner, app, model -> model.popup().isDefined());

            // A key pressed in the help runs it, as Enter on its row does.
            pilot.press('@');
            awaitModel(testRunner, app, model -> model.popup().isEmpty());
            pilot.pause();

            assertEquals(CommandLogPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void escapeInTheFilesOfACommitGivesTheFocusBackToTheCommitsAsTheUpdateAsks() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press(KeyCode.ENTER);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView().files().commitFiles().isDefined());
            pilot.pause();
            assertEquals(FilesPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));

            pilot.press(KeyCode.ESCAPE);
            pilot.pause();

            // Back to the list the files were opened from (ADR 141, 207); they stay listed.
            assertEquals(CommitsPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
            assertEquals(Option.none(), app.model().repoView().files().locked());
        } finally {
            app.onStop();
        }
    }

    @Test
    void escapeChosenFromTheHelpInTheFilesOfACommitGivesTheCommitsTheFocusOnceTheHelpIsClosed() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press(KeyCode.ENTER);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView().files().commitFiles().isDefined());
            pilot.pause();
            pilot.press('?');
            awaitModel(testRunner, app, model -> model.popup().isDefined());

            // Escape closes the help itself: its row is chosen with Enter.
            // It moves: it comes after the keys that act, among the moves the help can run.
            List<Keymap.Binding<?>> keys = Keymap.standard().bindings(Scopes.COMMIT_FILES.id());
            int close = keys.filter(binding -> !binding.moves())
                    .appendAll(keys.filter(binding -> binding.kind() == Keymap.Binding.Kind.NAVIGATION))
                    .indexWhere(binding -> binding.descriptionKey().equals("changes.help.commitFiles.close"));
            for (int i = 0; i < close; i++) {
                pilot.press(KeyCode.DOWN);
            }
            pilot.press(KeyCode.ENTER);
            awaitModel(testRunner, app, model -> model.popup().isEmpty());
            pilot.pause();

            // The help gives the focus back to the files as it closes; the commits take it from them (ADR 207).
            assertEquals(Option.none(), app.model().repoView().files().locked());
            assertEquals(CommitsPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void escapeInTheWorkingTreeTheLockedBranchesFollowGivesTheFocusBackToTheBranches() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, BranchesPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> model.repo().branches() instanceof Loadable.Loaded);
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            // F locks the files to the branches (ADR 149); the branch checked out, highlighted again, lists the
            // working tree.
            pilot.press('F');
            awaitModel(
                    testRunner, app, model -> model.repoView().files().locked().isDefined());
            pilot.pause();
            SettledPilot.focus(testRunner, BranchesPanel.ID, app.drawnAt::size);
            pilot.press(KeyCode.DOWN);
            pilot.pause();
            pilot.press(KeyCode.UP);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView().files().commitFiles().isEmpty());
            SettledPilot.focus(testRunner, FilesPanel.ID, app.drawnAt::size);
            assertTrue(app.model().repoView().files().locked().isDefined());

            pilot.press(KeyCode.ESCAPE);
            pilot.pause();

            // Escape in the files lets go, and gives the focus back to the list they were locked to (ADR 149, 207).
            assertEquals(Option.none(), app.model().repoView().files().locked());
            assertEquals(BranchesPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void aClickOnTheCommandLogGivesItTheFocusAndEscapeGivesItBack() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(testRunner, app, model -> shownCommit(model).contains(commits.get(0)));
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);

            Rect log = pilot.findElement(CommandLogPanel.ID);
            pilot.mousePress(MouseButton.LEFT, log.left() + 3, log.top() + 1);
            pilot.pause();

            assertEquals(CommandLogPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
            // The model keeps the pane the focus was in: the content panel still shows its commit.
            assertTrue(app.model().shownPane().contains(CommitsPanel.PANE));

            pilot.press(KeyCode.ESCAPE);
            pilot.pause();

            assertEquals(CommitsPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void aPopupThatClosesGivesTheFocusBackInTheNextFrame() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press('?');
            assertEquals(HelpDialog.ID, onRenderThread(testRunner, () -> app.drawnWith));
            // The loads the popup's reports start each draw a frame once they are done, which would hide a missing one.
            pilot.pause(QUIET);

            pilot.press(KeyCode.ESCAPE);
            // The frame the key draws gives the focus back, and asks for the next one, which is drawn with it.
            pilot.pause();

            assertEquals(CommitsPanel.ID, onRenderThread(testRunner, () -> app.drawnWith));
        } finally {
            app.onStop();
        }
    }

    @Test
    void theSpinnerOfABusyBranchTurnsWithoutInput() throws Exception {
        CountDownLatch pulled = new CountDownLatch(1);
        TestApp app = new TestApp(new Env(new PullsSlowly(pulled).git()));
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, Scopes.BRANCHES.id(), app.drawnAt::size);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repo().branches().toOption().exists(branches -> !branches.isEmpty()));
            SettledPilot.of(testRunner, app.drawnAt::size).press('p');
            awaitModel(testRunner, app, model -> model.jobs().busy().containsKey(new BranchRef.Local(MAIN)));

            Instant from = Instant.now();
            Thread.sleep(SPINNING.toMillis());

            // The model's own clock draws one frame every 500 ms; the spinner asks for one every 120 ms.
            long turns = app.drawnAt.stream()
                    .filter(at -> at.isAfter(from))
                    .map(TimeText::spinnerFrame)
                    .distinct()
                    .count();
            assertTrue(turns >= 4, "the spinner showed " + turns + " frames in " + SPINNING);
        } finally {
            pulled.countDown();
            app.onStop();
        }
    }

    /**
     * A repository on {@code main}, which follows {@code origin/main}, where a pull runs until {@code pulled}.
     */
    private record PullsSlowly(CountDownLatch pulled) {

        public Branches branches() {
            return new StubBranches() {
                @Override
                public Either<GitError, List<Branch>> local() {
                    return Either.right(List.of(Fixtures.branch(
                            MAIN,
                            true,
                            new Sha("aaaa"),
                            Instant.EPOCH,
                            true,
                            true,
                            Option.of(new Upstream(new BranchRef.Remote(new RemoteBranch("origin", MAIN)), 0, 1)))));
                }
            };
        }

        public Remotes remotes() {
            return new StubRemotes() {
                @Override
                public Either<GitFailure, List<ExecutedCommand>> pull(PullMode mode) {
                    try {
                        pulled.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    return StubGit.ran();
                }
            };
        }

        Git git() {
            return StubGit.of().withBranches(branches()).withRemotes(remotes());
        }
    }

    private static Option<Sha> shownCommit(Model model) {
        return model.repoView().preview().commitDetail().map(Preview::key);
    }
}
