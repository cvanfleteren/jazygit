package net.vanfleteren.jazygit.features.changes.undo;

import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Phrase;

/**
 * Why there is nothing undo can do now (ADR 219), as the dialog that opens instead says it.
 */
public sealed interface UndoRefusal {

    /**
     * What the dialog says.
     */
    Phrase phrase();

    /**
     * The reflog has no move of HEAD to undo: it is empty, or holds only undos.
     */
    record NothingToUndo() implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.nothing");
        }
    }

    /**
     * The reflog does not go back to before the operation: its older entries expired.
     */
    record NothingBefore(String subject) implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.nothingBefore", subject);
        }
    }

    /**
     * The newest move is the first commit, which has no commit before it to go back to.
     */
    record FirstCommit() implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.firstCommit");
        }
    }

    /**
     * The newest move is one the reflog does not say enough of to undo, such as {@code am} or what another tool
     * wrote.
     */
    record Unknown(String subject) implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.unknown", subject);
        }
    }

    /**
     * A rebase, merge, cherry-pick, revert or bisect is not finished: aborting it is its undo.
     */
    record Unfinished() implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.unfinished");
        }
    }

    /**
     * The operation undone is more entries long than undo reads.
     */
    record TooLong(int entries) implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.tooLong", Phrase.count(entries));
        }
    }

    /**
     * The checkout undone left a branch that is no longer there.
     */
    record BranchGone(String branch) implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.branchGone", branch);
        }
    }

    /**
     * The reflog of the branch the rebase undone returned to does not have its finish, so where the branch was before
     * it is not known.
     */
    record RebaseStartUnknown(String branch) implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.rebaseStartUnknown", branch);
        }
    }

    /**
     * The reflog could not be read.
     */
    record Unreadable(Failure failure) implements UndoRefusal {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.refused.unreadable", Phrase.failure(failure));
        }
    }
}
