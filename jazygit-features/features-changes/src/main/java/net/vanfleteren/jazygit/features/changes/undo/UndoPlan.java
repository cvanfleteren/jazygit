package net.vanfleteren.jazygit.features.changes.undo;

import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;

/**
 * What undo is to do, as read from the reflog of HEAD (ADR 219).
 *
 * @param top    the newest entry of the reflog, where HEAD is: undo refuses when it is no longer the newest
 * @param undone the newest entry of the operation undone, which names it
 * @param before the entry just older than the operation: where HEAD goes back to
 * @param way    how HEAD goes back there
 */
public record UndoPlan(ReflogEntry top, ReflogEntry undone, ReflogEntry before, Way way) {

    /**
     * The move of HEAD that undoes the operation, resetting as {@code mode} says when the way is chosen.
     */
    public HeadMove move(ResetMode mode) {
        return switch (way) {
            case Way.Moving(HeadMove move) -> move;
            case Way.ChoosingReset _ -> new HeadMove.Reset(before.sha(), mode);
        };
    }

    /**
     * How HEAD goes back.
     */
    public sealed interface Way {

        /**
         * As {@code move} says.
         */
        record Moving(HeadMove move) implements Way {}

        /**
         * A reset back, whose mode the user chooses: the reflog does not say how the reset undone was done.
         */
        record ChoosingReset() implements Way {}
    }
}
