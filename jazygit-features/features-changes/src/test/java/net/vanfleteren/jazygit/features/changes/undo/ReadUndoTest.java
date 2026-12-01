package net.vanfleteren.jazygit.features.changes.undo;

import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.BEFORE;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.COMMIT;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.COMMIT_PLAN;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.ORIGIN_MAIN;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.TARGET;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.commit;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.collection.Set;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.util.concurrent.atomic.AtomicReference;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.history.History;
import net.vanfleteren.jazygit.core.git.history.StubHistory;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.Commit;
import net.vanfleteren.jazygit.core.repo.Divergence;
import net.vanfleteren.jazygit.core.repo.Reflog;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.Action;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.kernel.state.Env;
import org.junit.jupiter.api.Test;

/**
 * Reading what undo is to do: the reflog a page at a time until it tells, then what undoing changes (ADR 219).
 */
class ReadUndoTest {

    private static final Commit OFF = commit("aaaaaaa", "Fix the typo");

    @Test
    void aPlanComesWithTheCommitsItTakesOffAndHowManyOfThemArePushed() {
        Divergence divergence =
                new Divergence(new Divergence.Side(List.of(OFF), 1), new Divergence.Side(List.empty(), 0));
        AtomicReference<List<Sha>> others = new AtomicReference<>();
        Git git = git(page -> page == 0 ? List.of(COMMIT, BEFORE) : List.empty(), divergence, notPushed -> {
            others.set(notPushed);
            return HashSet.empty();
        });

        assertEquals(
                new UndoMsg.Planned(
                        COMMIT_PLAN,
                        new UndoSummary(Option.of(UndoFixtures.MAIN), divergence, 1, Option.of(ORIGIN_MAIN))),
                new ReadUndo(TARGET).run(new Env(git)));
        assertEquals(List.of(BEFORE.sha(), TARGET.upstream().get().tip()), others.get());
    }

    @Test
    void aRebaseLongerThanAPageIsReadOnTheNextPages() {
        ReflogEntry finish = entry(0, "1111111", "rebase (finish): x", new Action.Rebase("finish", "x"));
        List<ReflogEntry> picks = List.range(1, History.REFLOG_PAGE + 10)
                .map(place -> entry(place, "2222222", "rebase (pick): x", new Action.Rebase("pick", "x")));
        int startPlace = History.REFLOG_PAGE + 10;
        ReflogEntry start = entry(startPlace, "3333333", "rebase (start): x", new Action.Rebase("start", "x"));
        ReflogEntry before =
                entry(startPlace + 1, "4444444", "commit: b", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "b"));
        List<ReflogEntry> all = picks.prepend(finish).append(start).append(before);
        Git git = git(
                skip -> all.drop(skip).take(History.REFLOG_PAGE),
                new Divergence(new Divergence.Side(List.empty(), 0), new Divergence.Side(List.empty(), 0)),
                _ -> HashSet.empty());

        UndoMsg.Planned planned = assertInstanceOf(UndoMsg.Planned.class, new ReadUndo(TARGET).run(new Env(git)));
        assertEquals(before, planned.plan().before());
    }

    @Test
    void aRebaseRunFromAnotherBranchGoesBackToWhereItsOwnBranchWas() {
        // git rebase main feature, run from develop: the entry before its start is develop's commit.
        ReflogEntry finish = entry(
                0,
                "1111111",
                "rebase (finish): returning to refs/heads/feature",
                new Action.Rebase("finish", "returning to refs/heads/feature"));
        ReflogEntry start = entry(1, "3333333", "rebase (start): checkout main", new Action.Rebase("start", "x"));
        ReflogEntry develop = entry(2, "4444444", "commit: d", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "d"));
        ReflogEntry branchFinish = entry(
                0,
                "1111111",
                "rebase (finish): refs/heads/feature onto x",
                new Action.Rebase("finish", "refs/heads/feature onto x"));
        ReflogEntry featureBefore =
                entry(1, "5555555", "commit: f", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "f"));
        AtomicReference<BranchName> asked = new AtomicReference<>();
        Git git = StubGit.of().withHistory(new StubHistory() {
            @Override
            public Either<GitError, Reflog> reflog(int skip, int max) {
                return Either.right(new Reflog.Entries(skip == 0 ? List.of(finish, start, develop) : List.empty()));
            }

            @Override
            public Either<GitError, List<ReflogEntry>> reflog(BranchName branch, int max) {
                asked.set(branch);
                return Either.right(List.of(branchFinish, featureBefore));
            }
        });

        UndoMsg.Planned planned = assertInstanceOf(UndoMsg.Planned.class, new ReadUndo(TARGET).run(new Env(git)));

        assertEquals(new BranchName("feature"), asked.get());
        assertEquals(featureBefore, planned.plan().before());
        assertEquals(
                new HeadMove.Reset(featureBefore.sha(), ResetMode.KEEP),
                planned.plan().move(ResetMode.KEEP));
    }

    @Test
    void aRebaseThatChangedNothingIsPassedOverAndWhatCameBeforeItIsUndone() {
        // A rebase -i saved as it is: it ends where HEAD was, and its branch's reflog has no (finish).
        ReflogEntry finish = entry(
                0,
                "1111111",
                "rebase -i (finish): returning to refs/heads/feature",
                new Action.Rebase("finish", "returning to refs/heads/feature"));
        ReflogEntry pick = entry(1, "1111111", "rebase -i (pick): f", new Action.Rebase("pick", "f"));
        ReflogEntry start = entry(2, "2222222", "rebase -i (start): checkout x", new Action.Rebase("start", "x"));
        ReflogEntry fix = entry(3, "1111111", "commit: Fix", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "Fix"));
        ReflogEntry before =
                entry(4, "4444444", "commit: Before", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "Before"));
        Git git = StubGit.of().withHistory(new StubHistory() {
            @Override
            public Either<GitError, Reflog> reflog(int skip, int max) {
                return Either.right(
                        new Reflog.Entries(skip == 0 ? List.of(finish, pick, start, fix, before) : List.empty()));
            }

            @Override
            public Either<GitError, List<ReflogEntry>> reflog(BranchName branch, int max) {
                return Either.right(List.of(fix));
            }
        });

        UndoMsg.Planned planned = assertInstanceOf(UndoMsg.Planned.class, new ReadUndo(TARGET).run(new Env(git)));

        assertEquals(fix, planned.plan().undone());
        assertEquals(before, planned.plan().before());
    }

    @Test
    void aRebaseItsBranchsReflogDoesNotReachBackToIsRefused() {
        // The branch's reflog has expired: whether the rebase moved it is not known.
        ReflogEntry finish = entry(
                0,
                "1111111",
                "rebase -i (finish): returning to refs/heads/feature",
                new Action.Rebase("finish", "returning to refs/heads/feature"));
        ReflogEntry pick = entry(1, "1111111", "rebase -i (pick): f", new Action.Rebase("pick", "f"));
        ReflogEntry start = entry(2, "2222222", "rebase -i (start): checkout x", new Action.Rebase("start", "x"));
        ReflogEntry fix = entry(3, "1111111", "commit: Fix", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "Fix"));
        ReflogEntry before =
                entry(4, "4444444", "commit: Before", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "Before"));
        Git git = StubGit.of().withHistory(new StubHistory() {
            @Override
            public Either<GitError, Reflog> reflog(int skip, int max) {
                return Either.right(
                        new Reflog.Entries(skip == 0 ? List.of(finish, pick, start, fix, before) : List.empty()));
            }

            @Override
            public Either<GitError, List<ReflogEntry>> reflog(BranchName branch, int max) {
                return Either.right(List.empty());
            }
        });

        assertEquals(
                new UndoMsg.Refused(new UndoRefusal.RebaseStartUnknown("feature")),
                new ReadUndo(TARGET).run(new Env(git)));
    }

    @Test
    void anOperationLongerThanUndoReadsIsRefused() {
        ReflogEntry finish = entry(0, "1111111", "rebase (finish): x", new Action.Rebase("finish", "x"));
        Git git = git(
                skip -> List.range(skip, skip + History.REFLOG_PAGE)
                        .map(place -> place == 0
                                ? finish
                                : entry(place, "2222222", "rebase (pick): x", new Action.Rebase("pick", "x"))),
                new Divergence(new Divergence.Side(List.empty(), 0), new Divergence.Side(List.empty(), 0)),
                _ -> HashSet.empty());

        assertEquals(
                new UndoMsg.Refused(new UndoRefusal.TooLong(UndoPlanning.MAX_ENTRIES)),
                new ReadUndo(TARGET).run(new Env(git)));
    }

    @Test
    void aReflogThatCannotBeReadIsSaid() {
        Git git = StubGit.of().withHistory(new StubHistory() {
            @Override
            public Either<GitError, Reflog> reflog(int skip, int max) {
                return Either.left(new GitError.CommandFailed("log", 128));
            }
        });

        assertInstanceOf(
                UndoRefusal.Unreadable.class,
                assertInstanceOf(UndoMsg.Refused.class, new ReadUndo(TARGET).run(new Env(git)))
                        .refusal());
    }

    /**
     * A repository whose reflog gives {@code pages} from the entry skipped to, whose commits diverge as
     * {@code divergence} says, and that answers which commits are not pushed with {@code notPushed}.
     */
    private static Git git(
            java.util.function.IntFunction<List<ReflogEntry>> pages,
            Divergence divergence,
            java.util.function.Function<List<Sha>, Set<Sha>> notPushed) {
        return StubGit.of().withHistory(new StubHistory() {
            @Override
            public Either<GitError, Reflog> reflog(int skip, int max) {
                return Either.right(new Reflog.Entries(pages.apply(skip)));
            }

            @Override
            public Either<GitError, Divergence> divergence(Sha ours, Sha theirs, int max) {
                return Either.right(divergence);
            }

            @Override
            public Either<GitError, Set<Sha>> onlyOn(Sha tip, List<Sha> others, int max) {
                return Either.right(notPushed.apply(others));
            }
        });
    }
}
