package net.vanfleteren.jazygit.core.git.model;

/**
 * Which of the changes {@code Stashes.push} stashes, and which it leaves in the working tree.
 */
public enum StashMode {
    /**
     * All of them, staged, unstaged and untracked; the working tree is left clean.
     */
    ALL,
    /**
     * The staged and unstaged changes to tracked files, leaving the staged ones in the working tree and the index,
     * and the untracked files where they are: {@code git stash push --keep-index}.
     */
    KEEP_STAGED,
    /**
     * Only the staged changes, leaving the unstaged ones and the untracked files: {@code git stash push --staged}.
     */
    STAGED_ONLY,
    /**
     * Only the unstaged changes to tracked files, leaving the staged ones staged and the untracked files where
     * they are.
     */
    UNSTAGED_ONLY
}
