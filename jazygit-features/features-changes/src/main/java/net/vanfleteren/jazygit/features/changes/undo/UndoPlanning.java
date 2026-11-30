package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.IndexedSeq;
import io.vavr.collection.Seq;
import io.vavr.collection.Set;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.Action;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlan.Way;

/**
 * Reads from the reflog of HEAD what undo is to do (ADR 219). An operation is one entry, or, for a rebase and a pull
 * that rebases, the run from its {@code (finish)} or {@code (abort)} down to its {@code (start)}; an aborted rebase
 * changed nothing and is passed over. Each undo on top, {@link Action.Undo}, passes over one more operation, so that
 * undoing again walks further back.
 */
public final class UndoPlanning {

    /**
     * How many entries of the reflog undo reads at most to find the start of the operation it undoes.
     */
    public static final int MAX_ENTRIES = 1000;

    /**
     * How many entries of the reflog of a branch undo reads to find where a rebase of it started.
     */
    public static final int BRANCH_ENTRIES = 50;

    private static final String START = "start";
    private static final String FINISH = "finish";
    private static final String ABORT = "abort";
    private static final Pattern RETURNED = Pattern.compile("returning to refs/heads/(\\S+)");

    private UndoPlanning() {}

    /**
     * What undo is to do, given the newest {@code entries} of the reflog, newest first, and the local branches there
     * are.
     *
     * @param complete whether {@code entries} are all the reflog has: when they are not, reading more may tell
     */
    public static Planning plan(Seq<ReflogEntry> entries, boolean complete, Set<BranchName> branches) {
        return walk(entries.toVector(), complete, branches, 0, 0);
    }

    /**
     * The branch the rebase {@code plan} undoes returned to, as its {@code (finish)} says: {@code returning to
     * refs/heads/feature}. None when it undoes no rebase, or one of a detached HEAD.
     */
    public static Option<BranchName> rebased(UndoPlan plan) {
        return finished(plan.undone().action())
                .map(RETURNED::matcher)
                .filter(Matcher::matches)
                .flatMap(matcher -> BranchName.parse(matcher.group(1)));
    }

    /**
     * {@code plan}, which undoes a rebase of a branch, going back to where the branch was before it, as
     * {@code branchEntries}, the newest {@link #BRANCH_ENTRIES} of the branch's own reflog, say: the one after the
     * rebase's {@code (finish)}, written at the same commit and time. That {@code (finish)} need not be the newest:
     * what was undone since is above it. The entry just older than the rebase in the reflog of HEAD is not where the
     * branch was when the rebase was run from another branch, as {@code git rebase main feature} does: it checks out
     * where it rebases onto straight away.
     *
     * <p>Without that {@code (finish)}, where the branch was is not known, and nothing is undone: a rebase that
     * changed nothing writes none, but one that ended where it started is passed over before it gets here (ADR 220).
     */
    public static Planning onBranch(UndoPlan plan, Seq<ReflogEntry> branchEntries) {
        ReflogEntry undone = plan.undone();
        int finish = branchEntries.indexWhere(entry -> entry.sha().equals(undone.sha())
                && entry.time().equals(undone.time())
                && finished(entry.action()).isDefined());
        return finish >= 0 && finish + 1 < branchEntries.size()
                ? new Planning.Planned(new UndoPlan(
                        plan.top(),
                        undone,
                        branchEntries.get(finish + 1),
                        reset(branchEntries.get(finish + 1), ResetMode.KEEP)))
                : new Planning.Refused(new UndoRefusal.RebaseStartUnknown(
                        rebased(plan).map(BranchName::value).getOrElse("")));
    }

    /**
     * What the {@code (finish)} of a rebase, or of a pull that rebases, {@code action} is says after its step.
     */
    private static Option<String> finished(Action action) {
        return switch (action) {
            case Action.Rebase(String phase, String detail) when phase.equals(FINISH) -> Option.of(detail);
            case Action.Pull(Option<String> phase, String detail) when phase.contains(FINISH) -> Option.of(detail);
            default -> Option.none();
        };
    }

    /**
     * What undo is to do from the entry {@code at}, passing over {@code skip} operations first.
     */
    private static Planning walk(
            IndexedSeq<ReflogEntry> entries, boolean complete, Set<BranchName> branches, int at, int skip) {
        if (at >= entries.size()) {
            return complete ? new Planning.Refused(new UndoRefusal.NothingToUndo()) : new Planning.NeedsMore();
        }
        ReflogEntry entry = entries.get(at);
        if (entry.action() instanceof Action.Undo) {
            return walk(entries, complete, branches, at + 1, skip + 1);
        }
        return switch (span(entries, at)) {
            case Span.Ends(int end, boolean aborted)
            when aborted || stayed(entries, at, end) -> walk(entries, complete, branches, end, skip);
            case Span.Ends(int end, boolean _) when skip > 0 -> walk(entries, complete, branches, end, skip - 1);
            case Span.Ends(int end, boolean _) -> planned(entries, complete, branches, entry, end);
            case Span.Unfinished _ -> new Planning.Refused(new UndoRefusal.Unfinished());
            case Span.Open _ ->
                complete
                        ? new Planning.Refused(new UndoRefusal.NothingBefore(entry.subject()))
                        : new Planning.NeedsMore();
        };
    }

    /**
     * Whether the operation from the entry {@code at} to {@code end} left HEAD where it was: a reset to the commit HEAD
     * was at, as {@code git stash} and {@code reset --hard} write; a checkout of the branch checked out; or a rebase
     * that ended at the commit it started from. A checkout of another branch at the same
     * commit did change something.
     */
    private static boolean stayed(IndexedSeq<ReflogEntry> entries, int at, int end) {
        ReflogEntry entry = entries.get(at);
        return switch (entry.action()) {
            case Action.Reset _ ->
                end < entries.size() && entries.get(end).sha().equals(entry.sha());
            case Action.Checkout(String from, String to) -> from.equals(to);
            // A rebase -i saved as it is: it ends at the commit it started from.
            case Action.Rebase _, Action.Pull _ ->
                finished(entry.action()).isDefined()
                        && end < entries.size()
                        && entries.get(end).sha().equals(entry.sha());
            default -> false;
        };
    }

    /**
     * Where the operation whose newest entry is {@code at} ends.
     */
    private static Span span(IndexedSeq<ReflogEntry> entries, int at) {
        return phase(entries.get(at).action())
                .map(phase -> switch (phase) {
                    case FINISH, ABORT -> {
                        int start = entries.indexWhere(
                                entry -> phase(entry.action()).contains(START), at + 1);
                        yield start < 0 ? new Span.Open() : new Span.Ends(start + 1, phase.equals(ABORT));
                    }
                    default -> new Span.Unfinished();
                })
                .getOrElse(() -> new Span.Ends(at + 1, false));
    }

    /**
     * The step of a rebase {@code action} is, if it is one: of a rebase, or of a pull that rebases.
     */
    private static Option<String> phase(Action action) {
        return switch (action) {
            case Action.Rebase(String phase, String _) -> Option.of(phase).filter(step -> !step.isEmpty());
            case Action.Pull(Option<String> phase, String _) -> phase;
            default -> Option.none();
        };
    }

    /**
     * Undoing the operation whose newest entry is {@code undone}, going back to the entry {@code end}.
     */
    private static Planning planned(
            IndexedSeq<ReflogEntry> entries, boolean complete, Set<BranchName> branches, ReflogEntry undone, int end) {
        if (undone.action() instanceof Action.Committed(var kind, String _) && kind == ReflogEntry.CommitKind.INITIAL) {
            return new Planning.Refused(new UndoRefusal.FirstCommit());
        }
        if (end >= entries.size()) {
            return complete
                    ? new Planning.Refused(new UndoRefusal.NothingBefore(undone.subject()))
                    : new Planning.NeedsMore();
        }
        ReflogEntry before = entries.get(end);
        return way(undone, before, branches)
                .fold(
                        Planning.Refused::new,
                        way -> new Planning.Planned(new UndoPlan(entries.head(), undone, before, way)));
    }

    /**
     * How HEAD goes back to {@code before} to undo {@code undone}: a commit or an amend with its changes kept staged;
     * whatever rewrote the branch keeping the uncommitted changes, or refusing when one is in the way; a checkout by
     * checking out again what was before.
     */
    private static Either<UndoRefusal, Way> way(ReflogEntry undone, ReflogEntry before, Set<BranchName> branches) {
        return switch (undone.action()) {
            case Action.Committed(var kind, String _) ->
                Either.right(reset(
                        before,
                        switch (kind) {
                            case PLAIN, AMEND, INITIAL -> ResetMode.SOFT;
                            case MERGE, CHERRY_PICK -> ResetMode.KEEP;
                        }));
            case Action.Reset _ -> Either.right(new Way.ChoosingReset());
            case Action.Checkout(String from, String _) -> checkout(from, before, branches);
            // git rebase writes "rebase: checkout feature" when it only checks out a branch already up to date,
            // without what it left.
            case Action.Rebase(String phase, String _)
            when phase.isEmpty() -> Either.left(new UndoRefusal.Unknown(undone.subject()));
            case Action.Rebase _, Action.Merge _, Action.Pull _, Action.CherryPick _, Action.Revert _ ->
                Either.right(reset(before, ResetMode.KEEP));
            case Action.Other(String subject) -> Either.left(new UndoRefusal.Unknown(subject));
            // An undo is passed over before it gets here.
            case Action.Undo _ -> Either.left(new UndoRefusal.NothingToUndo());
        };
    }

    private static Way reset(ReflogEntry before, ResetMode mode) {
        return new Way.Moving(new HeadMove.Reset(before.sha(), mode));
    }

    /**
     * Checking out again the branch HEAD left, {@code from}; or, when HEAD was detached there, its commit.
     */
    private static Either<UndoRefusal, Way> checkout(String from, ReflogEntry before, Set<BranchName> branches) {
        return branches.find(branch -> branch.value().equals(from))
                .<Either<UndoRefusal, Way>>map(branch -> Either.right(new Way.Moving(new HeadMove.ToBranch(branch))))
                .getOrElse(() -> from.equals(before.sha().value())
                        ? Either.right(new Way.Moving(new HeadMove.Detached(before.sha())))
                        : Either.left(new UndoRefusal.BranchGone(from)));
    }

    /**
     * What the reflog read so far says undo is to do.
     */
    public sealed interface Planning {

        /**
         * Undo is to do {@code plan}.
         */
        record Planned(UndoPlan plan) implements Planning {}

        /**
         * There is nothing undo can do, for {@code refusal}.
         */
        record Refused(UndoRefusal refusal) implements Planning {}

        /**
         * The entries read end before the operation does: more are to be read.
         */
        record NeedsMore() implements Planning {}
    }

    /**
     * Where an operation ends in the reflog.
     */
    private sealed interface Span {

        /**
         * At the entry {@code end}, just older than it; an {@code aborted} rebase changed nothing.
         */
        record Ends(int end, boolean aborted) implements Span {}

        /**
         * A rebase not finished.
         */
        record Unfinished() implements Span {}

        /**
         * A rebase whose start is not among the entries read.
         */
        record Open() implements Span {}
    }
}
