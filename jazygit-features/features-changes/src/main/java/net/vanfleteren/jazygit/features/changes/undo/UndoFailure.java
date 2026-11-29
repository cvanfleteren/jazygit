package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.List;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Phrase;

/**
 * Why undo did not move HEAD, once confirmed (ADR 219).
 */
public sealed interface UndoFailure extends Failure.Phrased {

    @Override
    default List<ExecutedCommand> commands() {
        return List.empty();
    }

    /**
     * HEAD moved after the dialog read what to undo: undoing then would undo something else.
     */
    record HeadMoved() implements UndoFailure {

        @Override
        public Phrase phrase() {
            return Phrase.of("changes.undo.failed.headMoved");
        }
    }
}
