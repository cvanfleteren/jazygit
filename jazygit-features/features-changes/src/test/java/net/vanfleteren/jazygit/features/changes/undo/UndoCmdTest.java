package net.vanfleteren.jazygit.features.changes.undo;

import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.BEFORE;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.COMMIT;
import static net.vanfleteren.jazygit.features.changes.undo.UndoFixtures.COMMIT_PLAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.vavr.collection.List;
import io.vavr.control.Either;
import java.util.concurrent.atomic.AtomicReference;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.commits.StubCommits;
import net.vanfleteren.jazygit.core.git.history.StubHistory;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Reflog;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.Action;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.operation.OperationMsg;
import org.junit.jupiter.api.Test;

/**
 * Undoing moves HEAD, marked as an undo, unless HEAD moved since what to undo was read (ADR 219).
 */
class UndoCmdTest {

    private static final HeadMove BACK = new HeadMove.Reset(BEFORE.sha(), ResetMode.SOFT);
    private static final UndoCmd UNDO = new UndoCmd(COMMIT_PLAN, BACK);

    @Test
    void headGoesBackMarkedAsAnUndo() {
        AtomicReference<String> marked = new AtomicReference<>();

        assertInstanceOf(OperationMsg.Succeeded.class, UNDO.run(new Env(git(COMMIT, marked))));
        assertEquals(ReflogEntry.UNDO_ACTION, marked.get());
    }

    @Test
    void whenHeadMovedSinceNothingIsDone() {
        AtomicReference<String> marked = new AtomicReference<>();
        ReflogEntry later = UndoFixtures.entry(
                0, "eeeeeee", "commit: Outside", new Action.Committed(ReflogEntry.CommitKind.PLAIN, "Outside"));

        OperationMsg.Failed failed = assertInstanceOf(OperationMsg.Failed.class, UNDO.run(new Env(git(later, marked))));
        assertEquals(new UndoFailure.HeadMoved(), failed.failure());
        assertEquals(null, marked.get());
    }

    private static Git git(ReflogEntry top, AtomicReference<String> marked) {
        return StubGit.of()
                .withHistory(new StubHistory() {
                    @Override
                    public Either<GitError, Reflog> reflog(int skip, int max) {
                        return Either.right(new Reflog.Entries(List.of(top)));
                    }
                })
                .withCommits(new StubCommits() {
                    @Override
                    public Either<GitFailure, List<ExecutedCommand>> moveHead(HeadMove move, String reflogAction) {
                        marked.set(reflogAction);
                        return Either.right(List.empty());
                    }
                });
    }
}
