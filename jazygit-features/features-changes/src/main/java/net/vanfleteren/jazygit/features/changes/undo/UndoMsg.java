package net.vanfleteren.jazygit.features.changes.undo;

import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

/**
 * Undoing the last move of HEAD (ADR 219).
 */
public sealed interface UndoMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return UndoUpdate.update(model, this);
    }

    /**
     * The user asked to undo.
     */
    record Requested() implements UndoMsg {}

    /**
     * The reflog says undo is to do {@code plan}, which changes what {@code summary} says.
     */
    record Planned(UndoPlan plan, UndoSummary summary) implements UndoMsg {}

    /**
     * There is nothing undo can do now, for {@code refusal}.
     */
    record Refused(UndoRefusal refusal) implements UndoMsg {}

    /**
     * The user chose how to reset back, undoing a reset.
     */
    record ResetChosen(ResetMode mode) implements UndoMsg {}
}
