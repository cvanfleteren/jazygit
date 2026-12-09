package net.vanfleteren.jazygit.features.branches.tag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Clock;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.SampleData;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.features.branches.branch.checkout.CheckoutMsg;
import net.vanfleteren.jazygit.features.branches.panes.branches.BranchesPane;
import net.vanfleteren.jazygit.features.branches.panes.branches.BranchesPanel;
import net.vanfleteren.jazygit.features.branches.tag.content.TagsShown;
import net.vanfleteren.jazygit.features.branches.tag.create.CreateTagMsg;
import net.vanfleteren.jazygit.features.branches.tag.delete.DeleteTagMsg;
import net.vanfleteren.jazygit.features.branches.tag.push.PushTagMsg;
import net.vanfleteren.jazygit.features.changes.copy.CopyMsg;
import net.vanfleteren.jazygit.features.changes.panes.commits.CommitsPanel;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.view.BranchesTab;
import net.vanfleteren.jazygit.kernel.state.view.ViewMsg;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.Fills;
import net.vanfleteren.jazygit.kernel.ui.RenderedText;
import net.vanfleteren.jazygit.kernel.ui.SettledPilot;
import org.junit.jupiter.api.Test;

/**
 * The tags tab of the branches pane, with the app's keymap (ADR 216): its rows, newest first, and its keys. Space
 * checks out the tag's commit and {@code y} copies its sha, as on a commit; {@code n}, {@code d} and {@code P} create,
 * delete and push a tag; the brackets go round the tabs. On a commit of the log, {@code T} tags it.
 */
class BranchesPaneTagsTest {

    private static final Instant NOW = Instant.ofEpochSecond(1_000_000);
    private static final Sha COMMIT = new Sha("c".repeat(40));
    private static final TagEntry NEWEST = new TagEntry(
            new Tag("v2.0"),
            COMMIT,
            Option.of(new TagEntry.Annotation(new Sha("d".repeat(40)), "Ada", "Second release")),
            NOW.minusSeconds(120),
            "Second release");
    private static final TagEntry OLDER = new TagEntry(
            new Tag("v1.0"), new Sha("e".repeat(40)), Option.none(), NOW.minusSeconds(7_200), "First commit");
    private static final Model LOADED = TestModels.loaded(SampleData.git()).withNow(NOW);
    private static final Model TAGS = LOADED.withPart(
                    TagsView.PART, TagsView.NONE.withTags(new Loadable.Loaded<>(List.of(NEWEST, OLDER))))
            .mapRepoView(view -> view.withTab(BranchesPanel.PANE, TagsView.TAB));
    private static final Fills FILLS = Fills.NONE.with(BranchesPane.TABS, TagsShown::tab);

    @Test
    void theTabListsTheTagsNewestFirstAsATable() throws Exception {
        BranchesPanel panel = panel(new java.util.ArrayList<>());
        String screen;
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(() -> panel.render(TAGS, BranchesPanel.PANE))) {
            screen = RenderedText.ofLarge(testRunner, () -> panel.render(TAGS, BranchesPanel.PANE));
        }
        List<String> rows = List.of(screen.split("\n")).filter(line -> line.startsWith("│"));

        assertTrue(screen.contains("Tags"), screen);
        // A table, as lazygit has it: the subjects line up after the longest name.
        assertTrue(rows.get(0).contains("v2.0 Second release"), screen);
        assertTrue(rows.get(1).contains("v1.0 First commit"), screen);
    }

    @Test
    void spaceChecksOutTheCommitOfTheTagAndYCopiesItsSha() throws Exception {
        assertEquals(List.of(new CheckoutMsg.CommitRequested(COMMIT)), pressed(' ', CheckoutMsg.CommitRequested.class));
        assertEquals(List.of(new CopyMsg.ShaAsked(COMMIT)), pressed('y', CopyMsg.ShaAsked.class));
    }

    @Test
    void nCreatesATagAtHeadDDeletesTheTagAndCapitalPPushesIt() throws Exception {
        assertEquals(
                List.of(new CreateTagMsg.Requested(new Revision.Head())), pressed('n', CreateTagMsg.Requested.class));
        assertEquals(List.of(new DeleteTagMsg.Requested(NEWEST.tag())), pressed('d', DeleteTagMsg.Requested.class));
        assertEquals(List.of(new PushTagMsg.Requested(NEWEST.tag())), pressed('P', PushTagMsg.Requested.class));
    }

    @Test
    void theBracketsGoRoundToTheLocalBranches() throws Exception {
        assertEquals(
                List.of(new ViewMsg.TabChosen(BranchesPanel.PANE, BranchesTab.LOCAL.id())),
                pressed(']', ViewMsg.TabChosen.class));
    }

    @Test
    void capitalTTagsTheHighlightedCommitOfTheLog() throws Exception {
        Sha logged = LOADED.repo().commits().toOption().get().head().sha();
        java.util.List<Msg> sent = new java.util.ArrayList<>();
        CommitsPanel panel = new CommitsPanel(sent::add, Fills.NONE);
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(() -> panel.render(LOADED, CommitsPanel.PANE))) {
            SettledPilot.focus(testRunner, CommitsPanel.ID);
            RenderedText.of(testRunner, () -> panel.render(LOADED, CommitsPanel.PANE));
            SettledPilot.of(testRunner).press('T');
            SettledPilot.of(testRunner).pause();
            SettledPilot.of(testRunner).quit();
        }

        assertEquals(
                List.of(new CreateTagMsg.Requested(new Revision.Commit(logged))),
                List.ofAll(sent).filter(CreateTagMsg.Requested.class::isInstance));
    }

    private static BranchesPanel panel(java.util.List<Msg> sent) {
        return new BranchesPanel(sent::add, Clock.systemUTC(), Theme.Highlights.DEFAULT, FILLS);
    }

    /**
     * What pressing {@code key} in the tags tab, with the focus on its first, newest tag, sends of {@code kind}.
     */
    private static List<Msg> pressed(char key, Class<?> kind) throws Exception {
        java.util.List<Msg> sent = new java.util.ArrayList<>();
        BranchesPanel panel = panel(sent);
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(() -> panel.render(TAGS, BranchesPanel.PANE))) {
            SettledPilot.focus(testRunner, BranchesPanel.ID);
            RenderedText.of(testRunner, () -> panel.render(TAGS, BranchesPanel.PANE));
            SettledPilot.of(testRunner).press(key);
            SettledPilot.of(testRunner).pause();
            SettledPilot.of(testRunner).quit();
        }
        return List.ofAll(sent).filter(kind::isInstance);
    }
}
