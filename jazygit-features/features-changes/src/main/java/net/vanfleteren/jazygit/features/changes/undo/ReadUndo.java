package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.List;
import io.vavr.collection.Seq;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.history.History;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.Reflog;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlanning.Planning;
import net.vanfleteren.jazygit.features.changes.undo.UndoPlanning.Settled;
import net.vanfleteren.jazygit.kernel.state.Cmd;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Label;
import net.vanfleteren.jazygit.kernel.state.Msg;

/**
 * Reads the reflog of HEAD, a page at a time, until it tells what undo is to do, at most
 * {@link UndoPlanning#MAX_ENTRIES} entries, and for a rebase that of the branch it rebased; then the commits undoing
 * that takes off the branch and brings back, and how many of the first its upstream has (ADR 219).
 */
public record ReadUndo(UndoTarget target) implements Cmd {

    /**
     * How many of the commits undo takes off or brings back the dialog names.
     */
    static final int SHOWN = 5;

    @Override
    public Option<Label> label() {
        return Option.of(Label.of("changes.work.undo"));
    }

    @Override
    public Msg run(Env env) {
        History history = env.git().history();
        return planned(history, Settled.NONE)
                .flatMap(planning -> said(history, planning))
                .fold(error -> failed(Failure.of(error)), msg -> msg);
    }

    /**
     * What undo is to do, knowing what {@code settled} says of the rebases that ended where HEAD was; when the walk
     * asks about one more, its branch's reflog is read and undo plans again. Each time settles one more, so it ends.
     */
    private Either<GitError, Planning> planned(History history, Settled settled) {
        return read(history, List.empty(), settled).flatMap(planning -> switch (planning) {
            case Planning.Asks(ReflogEntry finish, BranchName branch) ->
                history.reflog(branch, UndoPlanning.BRANCH_ENTRIES).flatMap(entries -> switch (UndoPlanning.effect(
                        finish, entries)) {
                    case MOVED -> planned(history, settled.moved(finish.place()));
                    case UNCHANGED -> planned(history, settled.unchanged(finish.place()));
                    case UNKNOWN ->
                        Either.<GitError, Planning>right(
                                new Planning.Refused(new UndoRefusal.RebaseStartUnknown(branch.value())));
                });
            default -> onItsBranch(history, planning);
        });
    }

    /**
     * {@code planning}, going back to where the branch a rebase undone returned to was before it, as the branch's own
     * reflog says: HEAD's need not, when the rebase was run from another branch (ADR 219).
     */
    private static Either<GitError, Planning> onItsBranch(History history, Planning planning) {
        return planning instanceof Planning.Planned(UndoPlan plan)
                ? UndoPlanning.rebased(plan)
                        .map(branch -> history.reflog(branch, UndoPlanning.BRANCH_ENTRIES)
                                .map(entries -> UndoPlanning.onBranch(plan, entries)))
                        .getOrElse(Either.right(planning))
                : Either.right(planning);
    }

    /**
     * The message that says what {@code planning} found.
     */
    private Either<GitError, Msg> said(History history, Planning planning) {
        return switch (planning) {
            case Planning.Planned(UndoPlan plan) ->
                summary(history, plan).map(summary -> new UndoMsg.Planned(plan, summary));
            case Planning.Refused(UndoRefusal refusal) -> Either.right(new UndoMsg.Refused(refusal));
            // Reading stops only once it is known, and planning once nothing is asked.
            case Planning.NeedsMore _, Planning.Asks _ ->
                Either.right(new UndoMsg.Refused(new UndoRefusal.NothingToUndo()));
        };
    }

    @Override
    public Msg failed(Failure failure) {
        return new UndoMsg.Refused(new UndoRefusal.Unreadable(failure));
    }

    /**
     * What undo is to do, given the entries {@code read} so far, reading the next page when they do not tell, knowing
     * what {@code settled} says of the rebases that ended where HEAD was.
     */
    private Either<GitError, Planning> read(History history, Seq<ReflogEntry> read, Settled settled) {
        int skip = read.lastOption().map(entry -> entry.place() + 1).getOrElse(0);
        return history.reflog(skip, History.REFLOG_PAGE).flatMap(reflog -> {
            Seq<ReflogEntry> page = switch (reflog) {
                case Reflog.Entries(var entries) -> entries;
                case Reflog.Empty _ -> List.empty();
            };
            Seq<ReflogEntry> all = read.appendAll(page);
            Planning planning = UndoPlanning.plan(all, page.size() < History.REFLOG_PAGE, target.branches(), settled);
            if (!(planning instanceof Planning.NeedsMore)) {
                return Either.right(planning);
            }
            return all.size() < UndoPlanning.MAX_ENTRIES
                    ? read(history, all, settled)
                    : Either.right(new Planning.Refused(new UndoRefusal.TooLong(all.size())));
        });
    }

    /**
     * What undoing {@code plan} changes.
     */
    private Either<GitError, UndoSummary> summary(History history, UndoPlan plan) {
        return history.divergence(plan.top().sha(), plan.before().sha(), SHOWN)
                .flatMap(divergence -> target.upstream()
                        .filter(_ -> divergence.ahead().count() > 0)
                        .map(upstream -> history.onlyOn(
                                        plan.top().sha(),
                                        List.of(plan.before().sha(), upstream.tip()),
                                        History.MAX_COMMITS)
                                .map(notPushed -> divergence.ahead().count() - notPushed.size()))
                        .getOrElse(Either.right(0))
                        .map(pushed -> new UndoSummary(
                                target.branch(),
                                divergence,
                                pushed,
                                target.upstream().map(UndoTarget.Upstream::branch))));
    }
}
