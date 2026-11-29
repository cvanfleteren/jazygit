package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.Divergence;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;

/**
 * What undoing changes, as the dialog that asks first shows it (ADR 219).
 *
 * @param branch     the checked out branch, which undo moves; none when HEAD is detached
 * @param divergence the commits undo takes off the branch, {@link Divergence#ahead()}, and those it brings back,
 *                   {@link Divergence#behind()}
 * @param pushed     how many of those it takes off its upstream already has
 * @param upstream   the branch the checked out one follows, if any
 */
public record UndoSummary(
        Option<BranchName> branch, Divergence divergence, int pushed, Option<RemoteBranch> upstream) {}
