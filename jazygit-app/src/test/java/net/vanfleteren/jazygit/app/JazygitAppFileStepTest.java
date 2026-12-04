package net.vanfleteren.jazygit.app;

import static net.vanfleteren.jazygit.app.TestApp.SIZE;
import static net.vanfleteren.jazygit.app.TestApp.awaitModel;
import static net.vanfleteren.jazygit.app.TestApp.focusedId;
import static net.vanfleteren.jazygit.app.TestApp.onRenderThread;
import static net.vanfleteren.jazygit.app.TestApp.tickless;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.pilot.Pilot;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.util.function.Function;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.files.StubDiffs;
import net.vanfleteren.jazygit.core.git.files.StubStatus;
import net.vanfleteren.jazygit.core.git.model.ChangeType;
import net.vanfleteren.jazygit.core.git.model.CommitFile;
import net.vanfleteren.jazygit.core.git.model.DiffOptions;
import net.vanfleteren.jazygit.core.git.model.DiffText;
import net.vanfleteren.jazygit.core.git.model.Diffs;
import net.vanfleteren.jazygit.core.git.model.FileContent;
import net.vanfleteren.jazygit.core.git.model.FileEntry;
import net.vanfleteren.jazygit.core.git.model.RepoStatus;
import net.vanfleteren.jazygit.core.git.model.SampleData;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.Head;
import net.vanfleteren.jazygit.core.repo.RepoPath;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.features.changes.diff.DiffFilterSettings;
import net.vanfleteren.jazygit.features.changes.files.step.FileStepNotice;
import net.vanfleteren.jazygit.features.changes.panes.commits.CommitsPanel;
import net.vanfleteren.jazygit.features.changes.panes.files.FilesPanel;
import net.vanfleteren.jazygit.kernel.settings.DiffStyle;
import net.vanfleteren.jazygit.kernel.settings.Settings;
import net.vanfleteren.jazygit.kernel.settings.SettingsStore;
import net.vanfleteren.jazygit.kernel.state.AreaId;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.view.CommitFilesView;
import net.vanfleteren.jazygit.kernel.state.view.Preview;
import net.vanfleteren.jazygit.kernel.state.view.UnchangedNode;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import net.vanfleteren.jazygit.kernel.ui.content.ContentSources;
import org.junit.jupiter.api.Test;

/**
 * J and K in the content panel move the highlight of the files pane to the next and the previous file, and the content
 * keeps the focus (ADR 117); in the files pane itself they do the same, and the pane keeps the focus.
 */
class JazygitAppFileStepTest {

    private static final String DIR = "src/main/java/net/vanfleteren/jazygit/";
    private static final String SAMPLE_DATA = DIR + "model/SampleData.java";
    private static final String CONTENT_PANEL = DIR + "ui/ContentPanel.java";
    private static final String JAZYGIT_APP = DIR + "JazygitApp.java";

    @Test
    void jAndKMoveToTheNextAndThePreviousFileAndTheDiffKeepsTheFocus() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            Pilot pilot = inTheDiffOf(testRunner, app, SAMPLE_DATA);

            // From the directory of the first file, to that file, and past the directory of the next one to it.
            pilot.press('J');
            pilot.press('J');
            awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of(CONTENT_PANEL)));
            assertInContent(testRunner);

            // Staged before, unstaged now: the focus goes with the diff to the area that shows it.
            pilot.press('J');
            awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of(JAZYGIT_APP)));
            assertInContent(testRunner);

            pilot.press('K');
            awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of(CONTENT_PANEL)));
            assertInContent(testRunner);
        } finally {
            app.onStop();
        }
    }

    @Test
    void inTheFilesPaneJAndKMoveToTheNextAndThePreviousFileAndThePaneKeepsTheFocus() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            Pilot pilot = inTheFilesPaneOn(testRunner, app, SAMPLE_DATA);

            // From the directory of the first file, to that file, and past the directory of the next one to it.
            pilot.press('J');
            pilot.press('J');
            awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of(CONTENT_PANEL)));
            pilot.pause();
            assertEquals(FilesPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));

            pilot.press('K');
            awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of(SAMPLE_DATA)));
            pilot.pause();
            assertEquals(FilesPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));

            pilot.press('K');
            awaitModel(
                    testRunner, app, model -> model.outcome().notice().contains(new FileStepNotice.NoPreviousFile()));
        } finally {
            app.onStop();
        }
    }

    @Test
    void inTheFilesOfACommitInTheFilesPaneJMovesToItsNextFile() throws Exception {
        TestApp app = new TestApp(new Env(withCommitFiles()));
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView().preview().commitDetail().isDefined());
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press(KeyCode.ENTER);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView()
                            .files()
                            .commitFiles()
                            .exists(view -> view.files().toOption().isDefined()));
            for (int row = 0;
                    row < 5
                            && !onRenderThread(testRunner, () -> commitFileShown(app.model()))
                                    .contains("x.txt");
                    row++) {
                pilot.press(KeyCode.DOWN);
                pilot.pause();
            }
            awaitModel(testRunner, app, model -> commitFileShown(model).contains("x.txt"));

            pilot.press('J');
            awaitModel(testRunner, app, model -> commitFileShown(model).contains("y.txt"));
            pilot.pause();
            assertEquals(FilesPanel.ID, onRenderThread(testRunner, () -> focusedId(testRunner)));
        } finally {
            app.onStop();
        }
    }

    @Test
    void inTheRichStyleJMovesToTheNextFileToo() throws Exception {
        TestApp app = new TestApp(
                new Env(SampleData.git()),
                new SettingsStore.Loaded(Settings.DEFAULT.withDiffStyle(DiffStyle.RICH), Option.none()));
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            Pilot pilot = inTheDiffOf(testRunner, app, SAMPLE_DATA);

            pilot.press('J');
            pilot.press('J');

            awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of(CONTENT_PANEL)));
            assertInContent(testRunner);
        } finally {
            app.onStop();
        }
    }

    @Test
    void kOnTheFirstFileSaysThereIsNoPreviousOne() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            Pilot pilot = inTheDiffOf(testRunner, app, SAMPLE_DATA);

            pilot.press('K');

            awaitModel(
                    testRunner, app, model -> model.outcome().notice().contains(new FileStepNotice.NoPreviousFile()));
            assertEquals(Option.of(List.of(SAMPLE_DATA)), onRenderThread(testRunner, () -> shownFiles(app.model())));
            assertInContent(testRunner);
        } finally {
            app.onStop();
        }
    }

    @Test
    void jOnTheContentOfAnotherPaneDoesNothing() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView().preview().commitDetail().isDefined());
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press(KeyCode.RIGHT);
            pilot.pause();
            String area = onRenderThread(testRunner, () -> focusedId(testRunner));
            assertTrue(ContentSources.standard().focusable(area).isDefined(), area);
            Option<List<String>> files = onRenderThread(testRunner, () -> shownFiles(app.model()));

            pilot.press('J');
            pilot.pause();

            assertEquals(area, onRenderThread(testRunner, () -> focusedId(testRunner)));
            assertEquals(files, onRenderThread(testRunner, () -> shownFiles(app.model())));
            assertEquals(
                    Option.none(),
                    onRenderThread(testRunner, () -> app.model().outcome().notice()));
        } finally {
            app.onStop();
        }
    }

    @Test
    void jOnTheLastFileSaysThereIsNoNextOne() throws Exception {
        TestApp app = new TestApp();
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            Pilot pilot = inTheDiffOf(testRunner, app, SAMPLE_DATA);

            // The sample has six files: walked from the directory of the first, the seventh J finds none.
            for (int step = 0; step < 6; step++) {
                pilot.press('J');
                pilot.pause();
            }
            awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of("pom.xml")));
            assertEquals(
                    Option.none(),
                    onRenderThread(testRunner, () -> app.model().outcome().notice()));

            pilot.press('J');

            awaitModel(testRunner, app, model -> model.outcome().notice().contains(new FileStepNotice.NoNextFile()));
            assertEquals(Option.of(List.of("pom.xml")), onRenderThread(testRunner, () -> shownFiles(app.model())));
            assertInContent(testRunner);
        } finally {
            app.onStop();
        }
    }

    @Test
    void amongAllFilesTheWalkGoesOnThroughABinaryFileAndTheContentOfAFileWithoutChanges() throws Exception {
        TestApp app = new TestApp(new Env(allFiles()));
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, FilesPanel.ID, app.drawnAt::size);
            SettledPilot.of(testRunner, app.drawnAt::size).press('a');
            awaitModel(
                    testRunner, app, model -> model.repoView().files().shown().all());
            Pilot pilot = inTheDiffOf(testRunner, app, "a.txt");
            assertFocused(testRunner, AreaId.UNSTAGED);

            // From the root, which shows the diff of a.txt alone, to a.txt itself.
            pilot.press('J');
            pilot.pause();
            assertFocused(testRunner, AreaId.UNSTAGED);

            // A binary file shows a note, which holds the focus, so the next J still goes on.
            pilot.press('J');
            awaitWalked(testRunner, app, model -> unchangedShown(model).contains("b.bin"));
            pilot.pause();
            assertFocused(testRunner, AreaId.FILE_NOTE);

            pilot.press('J');
            awaitWalked(testRunner, app, model -> unchangedShown(model).contains("c.txt"));
            pilot.pause();
            assertFocused(testRunner, AreaId.FILE_CONTENT);

            pilot.press('K');
            awaitWalked(testRunner, app, model -> unchangedShown(model).contains("b.bin"));
            pilot.pause();
            assertFocused(testRunner, AreaId.FILE_NOTE);

            pilot.press('K');
            awaitWalked(
                    testRunner,
                    app,
                    model -> model.repoView().files().unchanged().isEmpty()
                            && shownFiles(model).contains(List.of("a.txt")));
            pilot.pause();
            assertFocused(testRunner, AreaId.UNSTAGED);
        } finally {
            app.onStop();
        }
    }

    @Test
    void inTheFilesOfACommitJMovesToItsNextFile() throws Exception {
        TestApp app = new TestApp(new Env(withCommitFiles()));
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView().preview().commitDetail().isDefined());
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press(KeyCode.ENTER);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView()
                            .files()
                            .commitFiles()
                            .exists(view -> view.files().toOption().isDefined()));
            for (int row = 0;
                    row < 5
                            && !onRenderThread(testRunner, () -> commitFileShown(app.model()))
                                    .contains("x.txt");
                    row++) {
                pilot.press(KeyCode.DOWN);
                pilot.pause();
            }
            awaitModel(testRunner, app, model -> commitFileShown(model).contains("x.txt"));
            pilot.press(KeyCode.RIGHT);
            pilot.pause();
            assertFocused(testRunner, AreaId.COMMIT_FILE);

            pilot.press('J');
            awaitModel(testRunner, app, model -> commitFileShown(model).contains("y.txt"));
            pilot.pause();
            assertFocused(testRunner, AreaId.COMMIT_FILE);

            pilot.press('J');
            awaitModel(testRunner, app, model -> model.outcome().notice().contains(new FileStepNotice.NoNextFile()));
        } finally {
            app.onStop();
        }
    }

    @Test
    void jStepsPastTheFilesWhoseChangesTheDiffFiltersHideAll() throws Exception {
        TestApp app = new TestApp(
                new Env(withImportsOnly()),
                new SettingsStore.Loaded(
                        Settings.DEFAULT
                                .withDiffStyle(DiffStyle.RICH)
                                .with(DiffFilterSettings.ENABLED, List.of("java-imports")),
                        Option.none()));
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            SettledPilot.focus(testRunner, CommitsPanel.ID, app.drawnAt::size);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView().preview().commitDetail().isDefined());
            Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
            pilot.press(KeyCode.ENTER);
            awaitModel(
                    testRunner,
                    app,
                    model -> model.repoView()
                            .files()
                            .commitFiles()
                            .exists(view -> view.files().toOption().isDefined()));
            for (int row = 0;
                    row < 5
                            && !onRenderThread(testRunner, () -> commitFileShown(app.model()))
                                    .contains("A.java");
                    row++) {
                pilot.press(KeyCode.DOWN);
                pilot.pause();
            }
            awaitModel(testRunner, app, model -> commitFileShown(model).contains("A.java"));
            pilot.press(KeyCode.RIGHT);
            pilot.pause();

            // B.java and C.java change only their imports, whose diffs are read as J reaches them.
            pilot.press('J');

            awaitModel(testRunner, app, model -> commitFileShown(model).contains("D.java"));
            pilot.pause();
            assertFocused(testRunner, AreaId.COMMIT_FILE);
        } finally {
            app.onStop();
        }
    }

    @Test
    void kRunFromTheHelpMovesToThePreviousFileAndTheDiffGetsTheFocusBack() throws Exception {
        TestApp app = new TestApp(
                new Env(SampleData.git()),
                new SettingsStore.Loaded(Settings.DEFAULT.withDiffStyle(DiffStyle.RICH), Option.none()));
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(app::frame, SIZE, tickless())) {
            app.start(testRunner);
            Pilot pilot = inTheDiffOf(testRunner, app, CONTENT_PANEL);
            pilot.press('?');
            awaitModel(testRunner, app, model -> model.popup().isDefined());

            // From the directory of ContentPanel.java, past it, to the file before.
            pilot.press('K');

            awaitModel(
                    testRunner,
                    app,
                    model -> model.popup().isEmpty() && shownFiles(model).contains(List.of(SAMPLE_DATA)));
            pilot.pause();
            assertInContent(testRunner);
        } finally {
            app.onStop();
        }
    }

    /**
     * A working tree with one changed file, {@code a.txt}, among two without changes: the binary {@code b.bin} and
     * {@code c.txt}.
     */
    private static Git allFiles() {
        return StubGit.of()
                .withStatus(new StubStatus() {
                    @Override
                    public Either<GitError, RepoStatus> read() {
                        return Either.right(new RepoStatus(
                                Head.onBranch(new BranchName("main"), new Sha("aaaa")),
                                List.of(new FileEntry(new RepoPath("a.txt"), ChangeType.MODIFIED, false, true))));
                    }

                    @Override
                    public Either<GitError, List<RepoPath>> allFiles() {
                        return Either.right(List.of("a.txt", "b.bin", "c.txt").map(RepoPath::new));
                    }

                    @Override
                    public Either<GitError, FileContent> content(RepoPath file) {
                        String path = file.value();
                        return Either.right(
                                path.equals("b.bin")
                                        ? new FileContent.Binary(12)
                                        : new FileContent.Text(DiffText.of("diff --git a/" + path + " b/" + path
                                                + "\n--- a/" + path + "\n+++ b/" + path + "\n@@ -1,1 +1,1 @@\n c\n")));
                    }
                })
                .withDiffs(new StubDiffs() {
                    @Override
                    public Either<GitError, Diffs> uncommitted(List<FileEntry> files, DiffOptions options) {
                        return Either.right(new Diffs("", "diff --git a/a.txt b/a.txt\n@@ -1 +1 @@\n-old\n+new\n"));
                    }
                });
    }

    /**
     * The sample repository, whose commits each changed {@code x.txt} and {@code y.txt}.
     */
    private static Git withCommitFiles() {
        Git sample = SampleData.git();
        return sample.withDiffs(new StubDiffs() {
            @Override
            public Either<GitError, DiffText> commitChanges(Sha sha, DiffOptions options) {
                return sample.diffs().commitChanges(sha, options);
            }

            @Override
            public Either<GitError, Diffs> uncommitted(List<FileEntry> files, DiffOptions options) {
                return sample.diffs().uncommitted(files, options);
            }

            @Override
            public Either<GitError, List<CommitFile>> commitFiles(Sha sha) {
                return Either.right(List.of(
                        new CommitFile(new RepoPath("x.txt"), ChangeType.MODIFIED),
                        new CommitFile(new RepoPath("y.txt"), ChangeType.MODIFIED)));
            }

            @Override
            public Either<GitError, DiffText> commitFileChanges(Sha sha, List<CommitFile> files, DiffOptions options) {
                return Either.right(DiffText.of(files.map(file -> "diff --git a/"
                                + file.path().value() + " b/" + file.path().value() + "\n@@ -1 +1 @@\n-old\n+new\n")
                        .mkString()));
            }
        });
    }

    /**
     * The sample repository, whose commits each changed {@code A.java} to {@code D.java}: the first and the last a line
     * of code, the two between only their imports.
     */
    private static Git withImportsOnly() {
        Git sample = SampleData.git();
        return sample.withDiffs(new StubDiffs() {
            @Override
            public Either<GitError, DiffText> commitChanges(Sha sha, DiffOptions options) {
                return sample.diffs().commitChanges(sha, options);
            }

            @Override
            public Either<GitError, Diffs> uncommitted(List<FileEntry> files, DiffOptions options) {
                return sample.diffs().uncommitted(files, options);
            }

            @Override
            public Either<GitError, List<CommitFile>> commitFiles(Sha sha) {
                return Either.right(List.of("A.java", "B.java", "C.java", "D.java")
                        .map(path -> new CommitFile(new RepoPath(path), ChangeType.MODIFIED)));
            }

            @Override
            public Either<GitError, DiffText> commitFileChanges(Sha sha, List<CommitFile> files, DiffOptions options) {
                return Either.right(DiffText.of(files.map(file -> "diff --git a/"
                                + file.path().value() + " b/" + file.path().value()
                                + "\n--- a/" + file.path().value() + "\n+++ b/"
                                + file.path().value() + "\n@@ -1 +1 @@\n"
                                + (file.path().equals(new RepoPath("B.java"))
                                                || file.path().equals(new RepoPath("C.java"))
                                        ? "-import a.B;\n+import a.C;\n"
                                        : "-int a;\n+int b;\n"))
                        .mkString()));
            }
        });
    }

    private static Option<String> unchangedShown(Model model) {
        return model.repoView()
                .files()
                .unchanged()
                .flatMap(node -> node instanceof UnchangedNode.File(var content)
                                && content.value() instanceof Loadable.Loaded<FileContent>
                        ? Option.of(content.key().value())
                        : Option.none());
    }

    private static Option<String> commitFileShown(Model model) {
        return model.repoView()
                .files()
                .commitFiles()
                .flatMap(CommitFilesView::diff)
                .filter(diff -> diff.value() instanceof Loadable.Loaded<DiffText>)
                .map(Preview::key)
                .filter(files -> files.size() == 1)
                .map(files -> files.head().path().value());
    }

    /**
     * Waits until {@code expected} holds of the model, as a step of J or K should get it to; failing, says where the
     * focus is, what the model noticed and what the content panel shows, which tells a step not taken from one taken
     * and undone.
     */
    private static void awaitWalked(ToolkitTestRunner testRunner, TestApp app, Function<Model, Boolean> expected)
            throws Exception {
        try {
            awaitModel(testRunner, app, expected);
        } catch (AssertionError timedOut) {
            String state = onRenderThread(
                    testRunner,
                    () -> "focus " + focusedId(testRunner)
                            + ", notice " + app.model().outcome().notice()
                            + ", unchanged " + app.model().repoView().files().unchanged()
                            + ", diff of " + shownFiles(app.model()));
            throw new AssertionError(timedOut.getMessage() + " (" + state + ")", timedOut);
        }
    }

    private static void assertFocused(ToolkitTestRunner testRunner, AreaId area) throws Exception {
        assertEquals(area.value(), onRenderThread(testRunner, () -> focusedId(testRunner)));
    }

    /**
     * Highlights the first node of the files pane that shows the diff of {@code path} alone, and moves the focus into
     * that diff.
     */
    private static Pilot inTheDiffOf(ToolkitTestRunner testRunner, TestApp app, String path) throws Exception {
        SettledPilot.focus(testRunner, FilesPanel.ID, app.drawnAt::size);
        Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
        for (int row = 0;
                row < 10
                        && !onRenderThread(testRunner, () -> shownFiles(app.model()))
                                .contains(List.of(path));
                row++) {
            pilot.press(KeyCode.DOWN);
            pilot.pause();
        }
        awaitModel(
                testRunner,
                app,
                model -> model.repoView()
                        .preview()
                        .fileDiff()
                        .exists(diff -> diff.value().toOption().isDefined()));
        pilot.press(KeyCode.RIGHT);
        pilot.pause();
        assertInContent(testRunner);
        return pilot;
    }

    /**
     * Highlights the first node of the files pane that shows the diff of {@code path} alone, the pane keeping the focus.
     */
    private static Pilot inTheFilesPaneOn(ToolkitTestRunner testRunner, TestApp app, String path) throws Exception {
        SettledPilot.focus(testRunner, FilesPanel.ID, app.drawnAt::size);
        Pilot pilot = SettledPilot.of(testRunner, app.drawnAt::size);
        for (int row = 0;
                row < 10
                        && !onRenderThread(testRunner, () -> shownFiles(app.model()))
                                .contains(List.of(path));
                row++) {
            pilot.press(KeyCode.DOWN);
            pilot.pause();
        }
        awaitModel(testRunner, app, model -> shownFiles(model).contains(List.of(path)));
        return pilot;
    }

    private static void assertInContent(ToolkitTestRunner testRunner) throws Exception {
        String focused = onRenderThread(testRunner, () -> focusedId(testRunner));
        assertTrue(ContentSources.standard().focusable(focused).isDefined(), focused);
    }

    private static Option<List<String>> shownFiles(Model model) {
        return model.repoView()
                .preview()
                .fileDiff()
                .map(Preview::key)
                .map(files -> files.map(file -> file.path().value()));
    }
}
