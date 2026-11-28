package net.vanfleteren.jazygit.features.changes.stash;

import net.vanfleteren.jazygit.core.git.model.StashMode;
import net.vanfleteren.jazygit.kernel.state.popup.Popup;

/**
 * Asking which of the changes to stash.
 *
 * @param staged   whether some change is staged, which stashing the staged ones only, or keeping them, needs
 * @param unstaged whether some tracked file has an unstaged change, which stashing those only needs
 */
public record StashModePopup(boolean staged, boolean unstaged) implements Popup {

    /**
     * Whether stashing in {@code mode} has anything to stash, or to keep.
     */
    public boolean offers(StashMode mode) {
        return switch (mode) {
            case ALL -> true;
            case KEEP_STAGED, STAGED_ONLY -> staged;
            case UNSTAGED_ONLY -> unstaged;
        };
    }
}
