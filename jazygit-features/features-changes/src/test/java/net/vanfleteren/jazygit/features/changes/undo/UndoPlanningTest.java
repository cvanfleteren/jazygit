package net.vanfleteren.jazygit.features.changes.undo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.collection.Set;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.Fixtures;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.Action;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.CommitKind;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlan.Way;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlanning.Planning;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlanning.RebaseEffect;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlanning.Settled;
import org.junit.jupiter.api.Test;

/**
 * What undo reads from the reflog of HEAD that it is to do (ADR 219).
 */
class UndoPlanningTest {

    private static final Set<BranchName> BRANCHES = HashSet.of(new BranchName("main"), new BranchName("feature"));

    @Test
    void aCommitOrAnAmendGoesBackSoftlySoItsChangesStayStaged() {
        assertEquals(new HeadMove.Reset(sha(1), ResetMode.SOFT), move(plan(commit("Fix"), commit("Before"))));
        assertEquals(
                new HeadMove.Reset(sha(1), ResetMode.SOFT),
                move(plan(committed(CommitKind.AMEND, "Fix"), commit("Before"))));
    }

    @Test
    void whatRewroteTheBranchGoesBackKeepingTheUncommittedChanges() {
        List.of(
                        merge(),
                        cherryPick(),
                        revert(),
                        pull(Option.none()),
                        committed(CommitKind.MERGE, "Merge branch 'f'"),
                        committed(CommitKind.CHERRY_PICK, "Add c"))
                .forEach(undone ->
                        assertEquals(new HeadMove.Reset(sha(1), ResetMode.KEEP), move(plan(undone, commit("Before")))));
    }

    @Test
    void aRebaseIsUndoneWholeBackToBeforeItStarted() {
        UndoPlan plan = planned(plan(
                rebase("finish"), rebase("pick"), rebase("pick"), rebase("start"), commit("Before"), commit("Older")));

        assertEquals(new HeadMove.Reset(sha(4), ResetMode.KEEP), move(plan));
        assertEquals(0, plan.undone().place());
        assertEquals(0, plan.top().place());
    }

    @Test
    void aPullThatRebasedIsUndoneWholeToo() {
        assertEquals(
                new HeadMove.Reset(sha(3), ResetMode.KEEP),
                move(plan(
                        pull(Option.of("finish")),
                        pull(Option.of("pick")),
                        pull(Option.of("start")),
                        commit("Before"))));
    }

    @Test
    void anAbortedRebaseChangedNothingAndIsPassedOver() {
        assertEquals(
                new HeadMove.Reset(sha(4), ResetMode.SOFT),
                move(plan(rebase("abort"), rebase("pick"), rebase("start"), commit("Fix"), commit("Before"))));
    }

    @Test
    void anUnfinishedRebaseIsRefused() {
        assertEquals(
                new Planning.Refused(new UndoRefusal.Unfinished()),
                plan(rebase("pick"), rebase("start"), commit("Before")));
    }

    @Test
    void aResetIsUndoneTheWayTheUserChooses() {
        UndoPlan plan = planned(plan(reset(), commit("Before")));

        assertEquals(new Way.ChoosingReset(), plan.way());
        assertEquals(new HeadMove.Reset(sha(1), ResetMode.MIXED), plan.move(ResetMode.MIXED));
    }

    @Test
    void aCheckoutChecksOutAgainWhatItLeft() {
        assertEquals(
                new HeadMove.ToBranch(new BranchName("feature")),
                move(plan(checkout("feature", "main"), commit("Before"))));
        assertEquals(new HeadMove.Detached(sha(1)), move(plan(checkout(sha(1).value(), "main"), commit("Before"))));
        assertEquals(
                new Planning.Refused(new UndoRefusal.BranchGone("gone")),
                plan(checkout("gone", "main"), commit("Before")));
    }

    @Test
    void eachUndoOnTopPassesOverOneMoreOperation() {
        // The commit and then the rebase were undone, so HEAD is where the rebase started: the commit before is next.
        assertEquals(
                new HeadMove.Reset(sha(7), ResetMode.SOFT),
                move(plan(
                        undo(),
                        undo(),
                        commit("Fix"),
                        rebase("finish"),
                        rebase("pick"),
                        rebase("start"),
                        commit("Before"),
                        commit("Older"))));
    }

    @Test
    void aNewOperationAfterAnUndoIsWhatIsUndoneNext() {
        // The new commit goes back to where the undo before it left HEAD; once it is undone too, the commit before
        // the one undone first is next.
        assertEquals(
                new HeadMove.Reset(sha(1), ResetMode.SOFT),
                move(plan(commit("New"), undo(), commit("Undone"), commit("Before"))));
        assertEquals(
                new HeadMove.Reset(sha(5), ResetMode.SOFT),
                move(plan(undo(), commit("New"), undo(), commit("Undone"), commit("Before"), commit("Older"))));
    }

    @Test
    void theFirstCommitHasNothingBeforeIt() {
        assertEquals(
                new Planning.Refused(new UndoRefusal.FirstCommit()), plan(committed(CommitKind.INITIAL, "Initial")));
    }

    @Test
    void aMoveTheReflogDoesNotSayEnoughOfIsRefusedRatherThanReachedPast() {
        assertEquals(
                new Planning.Refused(new UndoRefusal.Unknown("am: Patch")),
                plan(entry("am: Patch", new Action.Other("am: Patch")), commit("Before")));
    }

    @Test
    void anEmptyReflogOrOneOfOnlyUndosHasNothingToUndo() {
        assertEquals(new Planning.Refused(new UndoRefusal.NothingToUndo()), plan());
        assertEquals(new Planning.Refused(new UndoRefusal.NothingToUndo()), plan(undo(), commit("Undone")));
    }

    @Test
    void aReflogThatEndsBeforeTheOperationDoesSaysSo() {
        assertEquals(new Planning.Refused(new UndoRefusal.NothingBefore("commit: Fix")), plan(commit("Fix")));
        assertEquals(
                new Planning.Refused(new UndoRefusal.NothingBefore("rebase (finish): x")),
                plan(rebase("finish"), rebase("pick")));
    }

    @Test
    void entriesThatEndBeforeTheOperationDoesAskForMore() {
        List<ReflogEntry> read = entries(rebase("finish"), rebase("pick"));

        assertEquals(new Planning.NeedsMore(), UndoPlanning.plan(read, false, BRANCHES));
        assertEquals(new Planning.NeedsMore(), UndoPlanning.plan(entries(commit("Fix")), false, BRANCHES));
        assertEquals(new Planning.NeedsMore(), UndoPlanning.plan(entries(undo()), false, BRANCHES));
    }

    @Test
    void aResetOrACheckoutThatLeftHeadWhereItWasIsPassedOverWithoutUsingUpAStep() {
        // git stash and reset --hard write "reset: moving to HEAD", at the commit HEAD was at.
        Shape stash = entry("reset: moving to HEAD", new Action.Reset("HEAD"));
        assertEquals(
                new HeadMove.Reset(sha(2), ResetMode.SOFT),
                move(UndoPlanning.plan(
                        List.of(
                                stash.at(0, sha(1)),
                                commit("Fix").at(1),
                                commit("Before").at(2)),
                        true,
                        BRANCHES)));
        assertEquals(
                new HeadMove.Reset(sha(2), ResetMode.SOFT),
                move(UndoPlanning.plan(
                        List.of(
                                checkout("main", "main").at(0, sha(1)),
                                commit("Fix").at(1),
                                commit("Before").at(2)),
                        true,
                        BRANCHES)));
        // Passed over, it is no step an undo on top passes over.
        assertEquals(
                new HeadMove.Reset(sha(4), ResetMode.SOFT),
                move(UndoPlanning.plan(
                        List.of(
                                undo().at(0),
                                stash.at(1, sha(2)),
                                commit("Undone").at(2),
                                commit("Fix").at(3),
                                commit("Before").at(4)),
                        true,
                        BRANCHES)));
    }

    @Test
    void aCheckoutOfAnotherBranchAtTheSameCommitIsStillUndone() {
        assertEquals(
                new HeadMove.ToBranch(new BranchName("feature")),
                move(UndoPlanning.plan(
                        List.of(
                                checkout("feature", "main").at(0, sha(1)),
                                commit("Before").at(1)),
                        true,
                        BRANCHES)));
    }

    @Test
    void aRebaseThatOnlyCheckedOutItsBranchIsRefusedForGitDoesNotSayWhatItLeft() {
        // git rebase main feature, with feature up to date, run from another branch.
        assertEquals(
                new Planning.Refused(new UndoRefusal.Unknown("rebase: checkout feature")),
                plan(entry("rebase: checkout feature", new Action.Rebase("", "checkout feature")), commit("Before")));
    }

    @Test
    void theBranchARebaseReturnedToIsNamedByItsFinish() {
        UndoPlan plan = planned(plan(
                entry(
                        "rebase (finish): returning to refs/heads/feature",
                        new Action.Rebase("finish", "returning to refs/heads/feature")),
                rebase("start"),
                commit("Before")));

        assertEquals(Option.of(new BranchName("feature")), UndoPlanning.rebased(plan));
        assertEquals(Option.none(), UndoPlanning.rebased(planned(plan(commit("Fix"), commit("Before")))));
    }

    @Test
    void aRebaseGoesBackToWhereItsBranchWasAsTheBranchsOwnReflogSays() {
        // git rebase main feature, run from develop: before its start is develop's commit, not feature's.
        UndoPlan plan = planned(plan(
                entry(
                        "rebase (finish): returning to refs/heads/feature",
                        new Action.Rebase("finish", "returning to refs/heads/feature")),
                rebase("start"),
                commit("On develop")));
        ReflogEntry finished = entry(
                        "rebase (finish): refs/heads/feature onto x",
                        new Action.Rebase("finish", "refs/heads/feature onto x"))
                .at(0, plan.undone().sha());
        ReflogEntry feature = commit("On feature").at(1, sha(9));

        UndoPlan corrected = planned(UndoPlanning.onBranch(plan, List.of(finished, feature)));

        assertEquals(new HeadMove.Reset(sha(9), ResetMode.KEEP), move(corrected));
        assertEquals(feature, corrected.before());
    }

    @Test
    void walkingBackToARebaseFindsItsFinishBelowWhatWasUndoneSince() {
        // Rebase, commit, undo the commit: the undo is the newest entry of the branch's reflog too.
        UndoPlan plan = planned(plan(
                undo(),
                commit("Fix"),
                entry(
                        "rebase (finish): returning to refs/heads/feature",
                        new Action.Rebase("finish", "returning to refs/heads/feature")),
                rebase("start"),
                commit("Before")));
        ReflogEntry undone = plan.undone();
        ReflogEntry featureBefore = commit("On feature").at(3, sha(9));

        UndoPlan corrected = planned(UndoPlanning.onBranch(
                plan,
                List.of(
                        undo().at(0, plan.top().sha()),
                        commit("Fix").at(1, sha(1)),
                        entry(
                                        "rebase (finish): refs/heads/feature onto x",
                                        new Action.Rebase("finish", "refs/heads/feature onto x"))
                                .at(2, undone.sha(), undone.time()),
                        featureBefore)));

        assertEquals(featureBefore, corrected.before());
        assertEquals(new HeadMove.Reset(sha(9), ResetMode.KEEP), move(corrected));
    }

    @Test
    void aRebaseThatEndedWhereHeadWasIsAskedAboutAndPassedOverWhenItChangedNothing() {
        // A rebase -i saved as it is ends at the commit it started from, and writes no (finish) to its branch's reflog.
        // HEAD's reflog alone cannot tell it from a rebase run from another branch that ends at that branch's commit.
        ReflogEntry finish = noOpFinish().at(0, sha(3));
        List<ReflogEntry> entries = List.of(
                finish,
                rebase("pick").at(1, sha(3)),
                rebase("start").at(2),
                commit("Fix").at(3),
                commit("Before").at(4));

        assertEquals(new Planning.Asks(finish, new BranchName("feature")), UndoPlanning.plan(entries, true, BRANCHES));
        assertEquals(
                RebaseEffect.UNCHANGED,
                UndoPlanning.effect(finish, List.of(commit("Fix").at(0, sha(3)))));
        assertEquals(
                new HeadMove.Reset(sha(4), ResetMode.SOFT),
                move(UndoPlanning.plan(entries, true, BRANCHES, Settled.NONE.unchanged(0))));
    }

    @Test
    void aRebaseThatChangedNothingDoesNotUseUpTheStepOfAnUndoAboveIt() {
        // Fix, a rebase -i saved as it is, then z, which passed over the rebase and undid Fix: Before is next.
        ReflogEntry finish = noOpFinish().at(1, sha(4));
        List<ReflogEntry> entries = List.of(
                undo().at(0, sha(5)),
                finish,
                rebase("pick").at(2, sha(4)),
                rebase("start").at(3),
                commit("Fix").at(4),
                commit("Before").at(5),
                commit("Older").at(6));

        assertEquals(new Planning.Asks(finish, new BranchName("feature")), UndoPlanning.plan(entries, true, BRANCHES));
        assertEquals(
                new HeadMove.Reset(sha(6), ResetMode.SOFT),
                move(UndoPlanning.plan(entries, true, BRANCHES, Settled.NONE.unchanged(1))));
    }

    @Test
    void whetherARebaseMovedItsBranchIsUnknownWhenTheBranchsReflogDoesNotReachBackToIt() {
        ReflogEntry finish = noOpFinish().at(3, sha(3));

        // Expired, or turned off.
        assertEquals(RebaseEffect.UNKNOWN, UndoPlanning.effect(finish, List.empty()));
        // All newer than the rebase: its (finish) may be among the entries not read.
        assertEquals(
                RebaseEffect.UNKNOWN,
                UndoPlanning.effect(
                        finish,
                        List.of(commit("Later").at(0, sha(8)), commit("Later").at(1, sha(7)))));
        // One as old as the rebase, as when git ran in the same second: the reflog reaches back to it.
        assertEquals(
                RebaseEffect.UNCHANGED,
                UndoPlanning.effect(
                        finish,
                        List.of(commit("Later").at(0, sha(8)), commit("Fix").at(3, sha(3)))));
    }

    @Test
    void aRebaseOfADetachedHeadThatEndedWhereItStartedChangedNothing() {
        Shape finish = entry(
                "rebase -i (finish): returning to " + sha(2).value(),
                new Action.Rebase("finish", "returning to " + sha(2).value()));

        assertEquals(
                new HeadMove.Reset(sha(3), ResetMode.SOFT),
                move(plan(List.of(
                        finish.at(0, sha(2)),
                        rebase("start").at(1),
                        commit("Fix").at(2),
                        commit("Before").at(3)))));
    }

    @Test
    void aFastForwardRunFromAnotherBranchIsUndoneNotPassedOver() {
        // On develop, git rebase develop feature: feature moves to develop's commit, where HEAD already was.
        Shape finish = entry(
                "rebase (finish): returning to refs/heads/feature",
                new Action.Rebase("finish", "returning to refs/heads/feature"));
        List<ReflogEntry> entries = List.of(
                finish.at(0, sha(2)),
                rebase("start").at(1, sha(2)),
                commit("On develop").at(2),
                commit("Before").at(3));
        ReflogEntry branchFinish = entry(
                        "rebase (finish): refs/heads/feature onto x",
                        new Action.Rebase("finish", "refs/heads/feature onto x"))
                .at(0, entries.head().sha(), entries.head().time());
        ReflogEntry featureBefore = entry("branch: Created from main", new Action.Other("branch: Created from main"))
                .at(1, sha(9));

        assertEquals(RebaseEffect.MOVED, UndoPlanning.effect(entries.head(), List.of(branchFinish, featureBefore)));
        UndoPlan plan = planned(UndoPlanning.plan(entries, true, BRANCHES, Settled.NONE.moved(0)));
        assertEquals(0, plan.undone().place());
        UndoPlan corrected = planned(UndoPlanning.onBranch(plan, List.of(branchFinish, featureBefore)));

        assertEquals(new HeadMove.Reset(sha(9), ResetMode.KEEP), move(corrected));
    }

    @Test
    void aRebaseWhoseFinishItsBranchsReflogDoesNotHaveIsRefused() {
        // git rebase -i main feature, saved as it is, run from develop: feature did not move, and HEAD's entry before
        // the rebase is develop's commit.
        UndoPlan plan = planned(plan(
                entry(
                        "rebase -i (finish): returning to refs/heads/feature",
                        new Action.Rebase("finish", "returning to refs/heads/feature")),
                rebase("start"),
                commit("On develop")));

        assertEquals(
                new Planning.Refused(new UndoRefusal.RebaseStartUnknown("feature")),
                UndoPlanning.onBranch(
                        plan, List.of(commit("On feature").at(0, plan.top().sha()))));
        assertEquals(
                new Planning.Refused(new UndoRefusal.RebaseStartUnknown("feature")),
                UndoPlanning.onBranch(
                        plan,
                        List.of(commit("Later").at(0, sha(8)), commit("Before").at(1))));
    }

    private static Shape noOpFinish() {
        return entry(
                "rebase -i (finish): returning to refs/heads/feature",
                new Action.Rebase("finish", "returning to refs/heads/feature"));
    }

    private static Planning plan(List<ReflogEntry> entries) {
        return UndoPlanning.plan(entries, true, BRANCHES);
    }

    private static Planning plan(Shape... shapes) {
        return UndoPlanning.plan(entries(shapes), true, BRANCHES);
    }

    private static UndoPlan planned(Planning planning) {
        return switch (planning) {
            case Planning.Planned(UndoPlan plan) -> plan;
            default -> throw new AssertionError("Not planned: " + planning);
        };
    }

    private static HeadMove move(Planning planning) {
        return move(planned(planning));
    }

    private static HeadMove move(UndoPlan plan) {
        return switch (plan.way()) {
            case Way.Moving(HeadMove move) -> move;
            case Way.ChoosingReset _ -> throw new AssertionError("A reset is chosen");
        };
    }

    private static List<ReflogEntry> entries(Shape... shapes) {
        return List.of(shapes).zipWithIndex().map(shape -> shape._1().at(shape._2()));
    }

    private static Sha sha(int place) {
        return new Sha("%040x".formatted(place + 1));
    }

    private static Shape commit(String message) {
        return committed(CommitKind.PLAIN, message);
    }

    private static Shape committed(CommitKind kind, String message) {
        return entry("commit: " + message, new Action.Committed(kind, message));
    }

    private static Shape rebase(String phase) {
        return entry("rebase (" + phase + "): x", new Action.Rebase(phase, "x"));
    }

    private static Shape pull(Option<String> phase) {
        return entry("pull: x", new Action.Pull(phase, "x"));
    }

    private static Shape merge() {
        return entry("merge f: Fast-forward", new Action.Merge("f", "Fast-forward"));
    }

    private static Shape cherryPick() {
        return entry("cherry-pick: Add c", new Action.CherryPick("Add c"));
    }

    private static Shape revert() {
        return entry("revert: Revert \"c\"", new Action.Revert("Revert \"c\""));
    }

    private static Shape reset() {
        return entry("reset: moving to HEAD~1", new Action.Reset("HEAD~1"));
    }

    private static Shape checkout(String from, String to) {
        return entry("checkout: moving from " + from + " to " + to, new Action.Checkout(from, to));
    }

    private static Shape undo() {
        return entry(ReflogEntry.UNDO_ACTION + ": updating HEAD", new Action.Undo());
    }

    private static Shape entry(String subject, Action action) {
        return new Shape(subject, action);
    }

    /**
     * An entry, before it has its place in the reflog.
     */
    private record Shape(String subject, Action action) {

        ReflogEntry at(int place) {
            return at(place, sha(place));
        }

        /**
         * The entry at {@code place}, HEAD moved to the commit {@code sha}.
         */
        ReflogEntry at(int place, Sha sha) {
            return at(place, sha, Instant.ofEpochSecond(1_000 - place));
        }

        /**
         * The entry at {@code place}, HEAD moved to the commit {@code sha} at {@code time}.
         */
        ReflogEntry at(int place, Sha sha, Instant time) {
            return new ReflogEntry(
                    place,
                    time,
                    subject,
                    action,
                    Fixtures.commit(sha, "Ada", "ada@example.com", Instant.EPOCH, "c", "", List.empty()));
        }
    }
}
