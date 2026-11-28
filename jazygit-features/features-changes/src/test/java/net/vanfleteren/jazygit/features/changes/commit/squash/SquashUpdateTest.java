package net.vanfleteren.jazygit.features.changes.commit.squash;

import static net.vanfleteren.jazygit.features.changes.commit.PushedModels.BASE;
import static net.vanfleteren.jazygit.features.changes.commit.PushedModels.MAIN;
import static net.vanfleteren.jazygit.features.changes.commit.PushedModels.ORIGIN_FEATURE;
import static net.vanfleteren.jazygit.features.changes.commit.PushedModels.onFollowingBranch;
import static net.vanfleteren.jazygit.features.changes.commit.PushedModels.warning;
import static net.vanfleteren.jazygit.kernel.state.TestModels.failed;
import static net.vanfleteren.jazygit.kernel.ui.text.ErrorTexts.errorText;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.Fixtures;
import net.vanfleteren.jazygit.core.git.model.SquashMode;
import net.vanfleteren.jazygit.core.repo.Commit;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.features.changes.commit.PushedCheckCmd;
import net.vanfleteren.jazygit.features.changes.commit.search.SearchedModels;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.popup.PopupMsg;
import org.junit.jupiter.api.Test;

/**
 * Squashing a commit into the one below it.
 */
class SquashUpdateTest {

    private static final Commit ROOT = commit("c1", List.of());
    private static final Commit MIDDLE = commit("c2", List.of("c1"));
    private static final Commit TIP = commit("c3", List.of("c2"));
    private static final Commit MERGE = commit("c4", List.of("c3", "x"));

    private static Commit commit(String sha, List<String> parents) {
        return Fixtures.commit(
                new Sha(sha),
                "Ada",
                "ada@example.com",
                Instant.EPOCH,
                "Commit " + sha,
                "",
                parents.map(Sha::new).toList());
    }

    private static Model withCommits(Commit... commits) {
        return Update.update(TestModels.loaded(), TestModels.commitsLoaded(List.of(commits)))
                .model();
    }

    @Test
    void requestOpensTheQuestionWithTheCommitAndItsParent() {
        Model model = withCommits(TIP, MIDDLE, ROOT);

        Next next = Update.update(model, new SquashMsg.Requested(TIP.sha()));

        assertEquals(Option.of(new SquashPopup(TIP, MIDDLE.sha())), next.model().popup(SquashPopup.class));
        assertEquals(List.of(), next.cmds());
    }

    @Test
    void aCommitTheSearchFoundOlderThanTheLogGoesIntoItsParent() {
        Commit old = commit("o2", List.of("o1"));
        Model model = SearchedModels.searched(withCommits(TIP, MIDDLE, ROOT), "old", List.of(old));

        assertEquals(
                Option.of(new SquashPopup(old, new Sha("o1"))),
                Update.update(model, new SquashMsg.Requested(old.sha())).model().popup(SquashPopup.class));
    }

    @Test
    void theFirstCommitHasNothingToSquashInto() {
        Model model = withCommits(MIDDLE, ROOT);

        assertEquals(
                Option.none(),
                Update.update(model, new SquashMsg.Requested(ROOT.sha()))
                        .model()
                        .popup(SquashPopup.class));
    }

    @Test
    void aMergeCannotBeSquashed() {
        Model model = withCommits(MERGE, TIP, MIDDLE, ROOT);

        assertEquals(
                Option.none(),
                Update.update(model, new SquashMsg.Requested(MERGE.sha()))
                        .model()
                        .popup(SquashPopup.class));
    }

    @Test
    void anUnknownCommitDoesNothing() {
        Model model = withCommits(TIP, MIDDLE, ROOT);

        assertEquals(
                Option.none(),
                Update.update(model, new SquashMsg.Requested(new Sha("elsewhere")))
                        .model()
                        .popup(SquashPopup.class));
    }

    @Test
    void confirmingClosesThePopupAndSquashes() {
        Model open = Update.update(withCommits(TIP, MIDDLE, ROOT), new SquashMsg.Requested(TIP.sha()))
                .model();

        Next next = Update.update(open, new PopupMsg.Confirmed(SquashPopup.class));

        assertEquals(List.of(new SquashCmd(new Sha("c3"), SquashMode.SQUASH)), next.cmds());
        assertEquals(Option.none(), next.model().popup(SquashPopup.class));
    }

    @Test
    void cancellingClosesThePopup() {
        Model open = Update.update(withCommits(TIP, MIDDLE, ROOT), new SquashMsg.Requested(TIP.sha()))
                .model();

        Next next = Update.update(open, new PopupMsg.Dismissed(SquashPopup.class));

        assertEquals(List.of(), next.cmds());
        assertEquals(Option.none(), next.model().popup(SquashPopup.class));
    }

    @Test
    void aFailureShowsTheError() {
        Next next = Update.update(
                TestModels.loaded(), failed(new SquashCmd(new Sha("aaaa"), SquashMode.SQUASH), "conflict"));

        assertEquals(Option.of("Squash failed: conflict"), errorText(next.model()));
    }

    // #722: a commit that may be pushed is read first, so the question can warn of the force push.
    @Test
    void onABranchFollowingARemoteOneTheCommitIsReadToBePushedFirst() {
        Model model = onFollowingBranch(withCommits(TIP, MIDDLE, ROOT));
        SquashMsg.Requested requested = new SquashMsg.Requested(TIP.sha());

        Next next = Update.update(model, requested);

        assertEquals(Option.none(), next.model().popup(SquashPopup.class));
        assertEquals(
                List.of(new PushedCheckCmd(TIP.sha(), ORIGIN_FEATURE, Option.of(MAIN), BASE, requested)), next.cmds());
    }

    @Test
    void aPushedCommitIsAskedAboutWithTheWarning() {
        Next next = Update.update(
                withCommits(TIP, MIDDLE, ROOT), new SquashMsg.Checked(TIP.sha(), Option.of(warning(false))));

        assertEquals(
                Option.of(new SquashPopup(TIP, MIDDLE.sha(), Option.of(warning(false)))),
                next.model().popup(SquashPopup.class));
    }

    @Test
    void aCommitThatCannotBeSquashedIsNotReadToBePushed() {
        Next next = Update.update(onFollowingBranch(withCommits(MIDDLE, ROOT)), new SquashMsg.Requested(ROOT.sha()));

        assertEquals(List.of(), next.cmds());
    }
}
