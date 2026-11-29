package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.Fixtures;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.Commit;
import net.vanfleteren.jazygit.core.repo.Divergence;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.Action;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.CommitKind;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.Sha;

/**
 * Entries of the reflog and plans of undo, for its tests.
 */
final class UndoFixtures {

    static final BranchName MAIN = new BranchName("main");
    static final RemoteBranch ORIGIN_MAIN = new RemoteBranch("origin", MAIN);
    static final ReflogEntry COMMIT =
            entry(0, "aaaaaaa", "commit: Fix the typo", new Action.Committed(CommitKind.PLAIN, "Fix the typo"));
    static final ReflogEntry BEFORE =
            entry(1, "bbbbbbb", "commit: Before", new Action.Committed(CommitKind.PLAIN, "Before"));
    static final ReflogEntry RESET = entry(0, "ccccccc", "reset: moving to HEAD~2", new Action.Reset("HEAD~2"));
    static final UndoPlan COMMIT_PLAN = new UndoPlan(
            COMMIT, COMMIT, BEFORE, new UndoPlan.Way.Moving(new HeadMove.Reset(BEFORE.sha(), ResetMode.SOFT)));
    static final UndoPlan RESET_PLAN = new UndoPlan(RESET, RESET, BEFORE, new UndoPlan.Way.ChoosingReset());
    static final UndoTarget TARGET = new UndoTarget(
            HashSet.of(MAIN),
            Option.of(MAIN),
            Option.of(new UndoTarget.Upstream(ORIGIN_MAIN, new Sha("d".repeat(40)))));

    private UndoFixtures() {}

    /**
     * The summary of undoing a commit that takes {@code off} off the branch and brings {@code back} back.
     */
    static UndoSummary summary(List<Commit> off, int offCount, List<Commit> back, int pushed) {
        return new UndoSummary(
                Option.of(MAIN),
                new Divergence(new Divergence.Side(off, offCount), new Divergence.Side(back, back.size())),
                pushed,
                Option.of(ORIGIN_MAIN));
    }

    static Commit commit(String shaPrefix, String summary) {
        return Fixtures.commit(
                new Sha((shaPrefix + "0".repeat(40)).substring(0, 40)),
                "Ada",
                "ada@example.com",
                Instant.EPOCH,
                summary,
                "",
                List.empty());
    }

    static ReflogEntry entry(int place, String shaPrefix, String subject, Action action) {
        return new ReflogEntry(place, Instant.ofEpochSecond(1_000 - place), subject, action, commit(shaPrefix, "c"));
    }
}
