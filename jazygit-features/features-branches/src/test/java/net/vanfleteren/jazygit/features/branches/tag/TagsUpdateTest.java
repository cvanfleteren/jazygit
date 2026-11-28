package net.vanfleteren.jazygit.features.branches.tag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.model.SampleData;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.features.branches.panes.branches.BranchesPanel;
import net.vanfleteren.jazygit.features.branches.tag.create.CreateTagCmd;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.KernelEvent;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.load.LoadCommits;
import net.vanfleteren.jazygit.kernel.state.view.BranchesTab;
import org.junit.jupiter.api.Test;

/**
 * Reading the tags while their tab of the branches pane is shown, one read at a time (ADR 216).
 */
class TagsUpdateTest {

    static final TagEntry V1 =
            new TagEntry(new Tag("v1"), new Sha("a".repeat(40)), Option.none(), Instant.EPOCH, "First");
    private static final Model HIDDEN = TestModels.loaded(SampleData.git());
    private static final Model SHOWN = HIDDEN.mapRepoView(view -> view.withTab(BranchesPanel.PANE, TagsView.TAB));

    @Test
    void showingTheTabReadsTheTags() {
        Next next = TagsUpdate.reacting(HIDDEN, new KernelEvent.TabShown(BranchesPanel.PANE, TagsView.TAB));

        assertEquals(List.of(new ReadTags()), next.cmds());
        assertTrue(view(next.model()).reading());
    }

    @Test
    void anotherTabShownReadsNothing() {
        Next next =
                TagsUpdate.reacting(HIDDEN, new KernelEvent.TabShown(BranchesPanel.PANE, BranchesTab.WORKTREES.id()));

        assertEquals(List.empty(), next.cmds());
        assertEquals(HIDDEN, next.model());
    }

    @Test
    void whileHiddenTheTagsAreNotReadAgain() {
        List<KernelEvent> events = events();

        assertEquals(
                events.map(event -> List.empty()),
                events.map(event -> TagsUpdate.reacting(HIDDEN, event).cmds()));
    }

    @Test
    void whileShownTheyAreReadAgainAfterAnOperationAFetchTheLogAndAnotherWorktree() {
        Model read = TagsUpdate.update(SHOWN, new TagsMsg.Read(List.of(V1))).model();
        List<KernelEvent> events = events();

        assertEquals(
                events.map(event -> List.of(new ReadTags())),
                events.map(event -> TagsUpdate.reacting(read, event).cmds()));
    }

    @Test
    void aReadAskedForWhileOneRunsFollowsItOnceItIsDone() {
        Model reading = TagsUpdate.reread(SHOWN).model();

        Next again = TagsUpdate.reacting(reading, new KernelEvent.OperationDone(false));
        assertEquals(List.empty(), again.cmds());

        Next done = TagsUpdate.update(again.model(), new TagsMsg.Read(List.of(V1)));
        assertEquals(List.of(new ReadTags()), done.cmds());
        assertEquals(new Loadable.Loaded<>(List.of(V1)), view(done.model()).tags());
    }

    @Test
    void whatWasReadStaysWhenReadingAgainFails() {
        Model read = TagsUpdate.update(TagsUpdate.reread(SHOWN).model(), new TagsMsg.Read(List.of(V1)))
                .model();

        Next failed = TagsUpdate.update(TagsUpdate.reread(read).model(), new TagsMsg.Failed(TestModels.refused("no")));

        assertEquals(new Loadable.Loaded<>(List.of(V1)), view(failed.model()).tags());
        assertFalse(view(failed.model()).reading());
    }

    @Test
    void aFirstReadThatFailsShowsTheFailure() {
        Failure failure = TestModels.refused("no");

        Next failed = TagsUpdate.update(TagsUpdate.reread(SHOWN).model(), new TagsMsg.Failed(failure));

        assertEquals(
                new Loadable.Failed<List<TagEntry>>(failure),
                view(failed.model()).tags());
    }

    @Test
    void theHighlightedTagIsKept() {
        Model read = TagsUpdate.update(SHOWN, new TagsMsg.Read(List.of(V1))).model();

        Model highlighted =
                TagsUpdate.update(read, new TagsMsg.Highlighted(V1.tag())).model();

        assertEquals(Option.of(V1), view(highlighted).highlightedEntry());
    }

    @Test
    void aTagOperationDoneReadsTheLogAgainForTheTagsOfItsCommits() {
        Next done = TagsUpdate.update(
                HIDDEN,
                new TagsMsg.Changed(
                        new CreateTagCmd(V1.tag(), new Revision.Head(), Option.none()), StubGit.executed("git tag")));

        assertTrue(
                done.cmds().exists(LoadCommits.class::isInstance), done.cmds().toString());
    }

    private static List<KernelEvent> events() {
        return List.of(
                new KernelEvent.LogRead(),
                new KernelEvent.OperationDone(false),
                new KernelEvent.RepositoryOpened(),
                new KernelEvent.Fetched());
    }

    private static TagsView view(Model model) {
        return model.part(TagsView.PART);
    }
}
