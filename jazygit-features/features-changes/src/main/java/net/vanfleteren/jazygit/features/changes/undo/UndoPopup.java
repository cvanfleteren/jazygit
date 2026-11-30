package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.kernel.state.popup.ConfirmablePopup;
import net.vanfleteren.jazygit.kernel.state.popup.Popup;

/**
 * The popups of undo (ADR 219).
 */
public sealed interface UndoPopup extends Popup {

    /**
     * Asking to confirm undoing what {@code plan} names, which changes what {@code summary} says.
     */
    record Confirming(UndoPlan plan, UndoSummary summary) implements UndoPopup, ConfirmablePopup {

        @Override
        public Option<UndoCmd> confirm() {
            // The way is not chosen, so the mode goes unused.
            return Option.of(new UndoCmd(plan, plan.move(ResetMode.KEEP)));
        }
    }

    /**
     * Asking how to reset back, undoing the reset {@code plan} names: the reflog does not say how that was done.
     */
    record ChoosingReset(UndoPlan plan, UndoSummary summary) implements UndoPopup {}

    /**
     * Saying why there is nothing undo can do now.
     */
    record Refused(UndoRefusal refusal) implements UndoPopup {}
}
