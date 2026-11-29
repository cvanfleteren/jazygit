package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.Set;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.Sha;

/**
 * What the model knows that undo reads the reflog with (ADR 219).
 *
 * @param branches the local branches, which a checkout undone can go back to
 * @param branch   the checked out branch; none when HEAD is detached or the branches are not read yet
 * @param upstream the remote branch the checked out one follows and where it is, if the remote branches are read
 */
public record UndoTarget(Set<BranchName> branches, Option<BranchName> branch, Option<Upstream> upstream) {

    /**
     * The remote branch {@code branch} is at {@code tip}.
     */
    public record Upstream(RemoteBranch branch, Sha tip) {}
}
