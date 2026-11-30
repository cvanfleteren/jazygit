package net.vanfleteren.jazygit.core.git.model;

import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.Sha;

/**
 * A move of HEAD that undoes one before it (ADR 219): the checked out branch reset back, or what was checked out
 * before checked out again.
 */
public sealed interface HeadMove {

    /**
     * The checked out branch, or the detached HEAD, reset to {@code target}, doing with the changes {@code mode} says.
     */
    record Reset(Sha target, ResetMode mode) implements HeadMove {}

    /**
     * The local branch {@code branch} checked out.
     */
    record ToBranch(BranchName branch) implements HeadMove {}

    /**
     * HEAD detached at {@code sha}.
     */
    record Detached(Sha sha) implements HeadMove {}
}
