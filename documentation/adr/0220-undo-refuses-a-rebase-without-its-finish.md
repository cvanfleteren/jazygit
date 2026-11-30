# 220. Undo refuses a rebase whose branch's reflog has no finish for it

Date: 2026-11-30

## Context

ADR 219 takes a rebase back to the entry before its `rebase (finish): refs/heads/X onto …` in X's own reflog. When
X's reflog has no such entry, it went back to HEAD's entry before the rebase. git writes no entry to a branch that
keeps its commit, so that happens after a rebase that changed nothing, such as a `rebase -i` saved as it is. Run on X
itself, going back there was a no-op that used up a step of the walk back. Run from another branch
(`git rebase -i main feature` on `develop`), HEAD's entry before the rebase is the other branch's commit, and the
undo would have reset X onto it.

ADR 219 also said that undo refuses "when X moved otherwise". It does not check the entries above the `(finish)`:
commits put on X by other means, such as another worktree, are taken off with the rebase.

## Decision

- **A rebase that ended at the commit it started from is passed over**, as a reset to the commit HEAD was at is,
  without using up a step of the walk back.
- **Without a `(finish)` in X's reflog matching the rebase's commit and time, undo refuses**: "Undo cannot find where
  X was before the rebase". It no longer falls back to HEAD's entry before the rebase.
- **Commits above the `(finish)` in X's reflog are taken off with the rebase**, which the dialog lists before Enter.

## Consequences

- Undo never resets a rebased branch onto a commit read from another branch's moves.
- A rebase whose branch's reflog was expired or turned off is not undone; the reflog tab's `g` still resets by hand.
