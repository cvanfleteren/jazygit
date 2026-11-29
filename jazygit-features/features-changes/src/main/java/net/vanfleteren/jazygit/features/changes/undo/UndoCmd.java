package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Reflog;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.operation.GitOperationCmd;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;

/**
 * Undoes what {@code plan} names by moving HEAD as {@code move} says, marked in the reflog as an undo (ADR 219); not
 * when HEAD moved since the plan was read, as the newest entry of the reflog then tells.
 */
public record UndoCmd(UndoPlan plan, HeadMove move) implements GitOperationCmd {

    public static final Operation UNDO = Operation.of("changes.log.title.undo", "changes.error.undo.failed");

    @Override
    public Operation operation() {
        return UNDO;
    }

    @Override
    public Option<String> subject() {
        return Option.of(UndoDialogs.named(plan.undone().action()));
    }

    @Override
    public Msg run(Env env) {
        return env.git()
                .history()
                .reflog(0, 1)
                .fold(
                        error -> failed(Failure.of(error)),
                        reflog -> stillAtTop(reflog)
                                ? reported(perform(env.git()))
                                : failed(new UndoFailure.HeadMoved()));
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> perform(Git git) {
        return git.commits().moveHead(move, ReflogEntry.UNDO_ACTION);
    }

    /**
     * Whether the newest entry of {@code reflog} is still the one the plan was read at.
     */
    private boolean stillAtTop(Reflog reflog) {
        ReflogEntry top = plan.top();
        return reflog instanceof Reflog.Entries(var entries)
                && entries.headOption()
                        .exists(entry -> entry.sha().equals(top.sha())
                                && entry.time().equals(top.time())
                                && entry.subject().equals(top.subject()));
    }
}
