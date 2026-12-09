package net.vanfleteren.jazygit.features.changes.panes.files;

import static org.junit.jupiter.api.Assertions.*;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import dev.tamboui.tui.event.KeyCode;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import net.vanfleteren.jazygit.core.git.model.ChangeType;
import net.vanfleteren.jazygit.core.git.model.CommitFile;
import net.vanfleteren.jazygit.core.repo.RepoPath;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.PaneId;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.diff.Changes;
import net.vanfleteren.jazygit.kernel.state.load.SelectionMsg;
import net.vanfleteren.jazygit.kernel.state.view.CommitFilesView;
import net.vanfleteren.jazygit.kernel.state.view.Unlisted;
import net.vanfleteren.jazygit.kernel.state.view.UnlistedFor;
import net.vanfleteren.jazygit.kernel.toolkit.text.ShownTime;
import net.vanfleteren.jazygit.kernel.ui.RenderedText;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import org.junit.jupiter.api.Test;

/**
 * The files listed before staying listed a moment while the next are read (ADR 141), and the frame drawn once they
 * stop being listed, which then says the next are read.
 */
class FilesPanelKeptWhileReadTest {

    private static final Instant NOW = Instant.parse("2026-11-16T10:00:00Z");
    private static final CommitFilesView FIRST = CommitFilesView.of(
                    new Changes.OfCommit(new Sha("aaaa")), Scopes.COMMITS.pane(), FilesPanel.PANE)
            .withFollowed(true)
            .withFiles(new Loadable.Loaded<>(List.of(new CommitFile(new RepoPath("a.txt"), ChangeType.MODIFIED))));

    private static Model listing(CommitFilesView view) {
        return TestModels.loaded()
                .withNow(NOW)
                .mapRepoView(repoView -> repoView.mapFiles(files -> files.withCommitFiles(Option.of(view))));
    }

    @Test
    void aFrameIsDrawnWhenTheFilesBeforeStopBeingListed() {
        CommitFilesView next = CommitFilesView.of(
                        new Changes.OfCommit(new Sha("bbbb")), Scopes.COMMITS.pane(), FilesPanel.PANE)
                .withFollowed(true)
                .after(Option.of(FIRST), NOW);

        assertEquals(
                Option.of(NOW.plus(CommitFilesView.KEPT_WHILE_READ)),
                ShownTime.next(FilesPanel.shownTimes(listing(next)), NOW));
    }

    @Test
    void theFilesBeforeAreKeptWhileTheListIsInUseButNotInThePane() throws Exception {
        Model model = listing(
                CommitFilesView.of(new Changes.OfCommit(new Sha("bbbb")), Scopes.COMMITS.pane(), FilesPanel.PANE)
                        .withFollowed(true)
                        .after(Option.of(FIRST), NOW));
        FilesPanel panel = new FilesPanel(msg -> {}, () -> {});
        Option<PaneId> commits = Option.of(Scopes.COMMITS.pane());
        try (ToolkitTestRunner testRunner =
                ToolkitTestRunner.runTest(() -> panel.render(model, Option.none(), commits))) {
            String fromCommits = RenderedText.ofLarge(testRunner, () -> panel.render(model, Option.none(), commits));
            assertTrue(fromCommits.contains("Files of aaaa"), fromCommits);
            assertTrue(fromCommits.contains("a.txt"), fromCommits);

            String inThePane = RenderedText.ofLarge(testRunner, () -> panel.render(model, FilesPanel.PANE));
            assertTrue(inThePane.contains("Files of bbbb"), inThePane);
            assertFalse(inThePane.contains("a.txt"), inThePane);
        }
    }

    @Test
    void manyFilesAreCountedAndEnterListsThem() throws Exception {
        List<CommitFile> many = List.range(0, CommitFilesView.FOLLOWED_LIMIT + 1)
                .map(i -> new CommitFile(new RepoPath("f" + i + ".txt"), ChangeType.MODIFIED));
        Model model = listing(FIRST.withFiles(new Loadable.Loaded<>(many)));
        java.util.List<Msg> sent = new java.util.ArrayList<>();
        FilesPanel panel = new FilesPanel(sent::add, () -> {});
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(() -> panel.render(model, FilesPanel.PANE))) {
            String screen = RenderedText.ofLarge(testRunner, () -> panel.render(model, FilesPanel.PANE));
            assertTrue(screen.contains(" files changed · Enter to list them"), screen);
            assertFalse(screen.contains("f0.txt"), screen);

            SettledPilot.focus(testRunner, FilesPanel.ID);
            SettledPilot.of(testRunner).press(KeyCode.ENTER);
            SettledPilot.of(testRunner).quit();
        }

        assertEquals(java.util.List.of(new SelectionMsg.WholeListed()), sent);
    }

    @Test
    void enterListsNothingOnceTheCountedFilesGiveWayToARowWithNoneToList() throws Exception {
        List<CommitFile> many = List.range(0, CommitFilesView.FOLLOWED_LIMIT + 1)
                .map(i -> new CommitFile(new RepoPath("f" + i + ".txt"), ChangeType.MODIFIED));
        Model counted = listing(FIRST.withFiles(new Loadable.Loaded<>(many)));
        // A group of branches highlighted next: it has no files to list (ADR 141).
        Model unlisted = TestModels.loaded()
                .withNow(NOW)
                .mapRepoView(repoView -> repoView.mapFiles(files ->
                        files.withUnlisted(Option.of(new UnlistedFor(new Unlisted.Group(), Scopes.BRANCHES.pane())))));
        AtomicReference<Model> model = new AtomicReference<>(counted);
        java.util.List<Msg> sent = new java.util.ArrayList<>();
        FilesPanel panel = new FilesPanel(sent::add, () -> {});
        try (ToolkitTestRunner testRunner =
                ToolkitTestRunner.runTest(() -> panel.render(model.get(), FilesPanel.PANE))) {
            RenderedText.ofLarge(testRunner, () -> panel.render(model.get(), FilesPanel.PANE));
            model.set(unlisted);
            String screen = RenderedText.ofLarge(testRunner, () -> panel.render(model.get(), FilesPanel.PANE));
            assertTrue(screen.contains("A group: its branches list their files"), screen);

            SettledPilot.focus(testRunner, FilesPanel.ID);
            SettledPilot.of(testRunner).press(KeyCode.ENTER);
            SettledPilot.of(testRunner).quit();
        }

        assertFalse(sent.contains(new SelectionMsg.WholeListed()), sent::toString);
    }

    @Test
    void noFrameIsAskedForOnceTheFilesAreRead() {
        CommitFilesView read = CommitFilesView.of(
                        new Changes.OfCommit(new Sha("bbbb")), Scopes.COMMITS.pane(), FilesPanel.PANE)
                .withFollowed(true)
                .after(Option.of(FIRST), NOW)
                .withFiles(new Loadable.Loaded<>(List.empty()));

        assertEquals(Option.none(), ShownTime.next(FilesPanel.shownTimes(listing(read)), NOW));
    }
}
