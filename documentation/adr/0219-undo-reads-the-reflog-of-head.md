# 219. Undo reads the reflog of HEAD

Date: 2026-11-29

## Context

`wanted.md` item 5 asks for an undo key that reverses what the app last ran. `documentation/plans/reflog.md` §4
proposed snapshots of the refs before and after every operation, kept on the command log, with an undo kind on each
`Operation`. That touches every command and the kernel, and covers more than the common case: a commit, an amend or
a rebase the user regrets.

Those all move HEAD, and the reflog of HEAD records each move with a subject git writes untranslated:
`ReflogSubjects` already reads them as actions (ADR 186). The entry just older than an operation is where HEAD was
before it. This was settled in a grilling.

## Decision

- **`z` undoes the last move of HEAD**, bound in `Scopes.COMMITS` and `Scopes.REFLOG`. In the reflog it undoes the
  last move too, not the highlighted entry: `g` resets to that.
- **The reflog of HEAD alone tells what to undo.** No command, no `Operation` and nothing in the kernel changes; the
  feature is `features-changes`' `undo`; a rebase also reads its branch's reflog. It undoes any move the reflog
  shows, the app's or a terminal's.
- **An operation** is one entry, or, for a rebase and a pull that rebases, the run from its `(finish)` or `(abort)`
  down to its `(start)`. jazygit's drop, squash, fixup, reword and amend of an older commit are rebases, so they are
  undone whole. An aborted rebase changed nothing and is passed over. Several cherry-picks or reverts are undone one
  at a time: the reflog does not group them.
- **A rebase goes back to where its branch was**, as the branch's own reflog says: the entry before its
  `rebase (finish): refs/heads/X onto …`, X being the branch its `(finish): returning to refs/heads/X` names, found
  among X's newest 50 entries by its commit and time, below whatever was undone since. HEAD's entry just older than
  the rebase is not that when it was run from another branch: `git rebase main feature` checks out `main` straight
  away. A rebase that left X where it was writes no such entry; HEAD's entry before it is then right. When X moved
  otherwise, undo refuses. A bare `rebase: checkout X`, which git writes for a branch already up to date, does not say
  what HEAD left, and is refused.
- **Moves that left HEAD where it was are passed over**, as an aborted rebase is: a reset to the commit HEAD was at,
  which `git stash` and `reset --hard` write, and a checkout of the branch checked out.
- **How HEAD goes back**, to the entry just older than the operation:
  - `commit` and `commit (amend)`: `reset --soft`, so their changes stay staged.
  - Rebase, merge, pull, cherry-pick, revert, `commit (merge)` and `commit (cherry-pick)`: `reset --keep`, which keeps
    the uncommitted changes, or refuses, naming the file in the way. Nothing is stashed.
  - A reset: the reflog does not say its mode, so a dialog asks: mixed (preselected), soft, or keep. Keep is offered
    in place of hard: it undoes a hard reset made on a clean tree and never discards changes, so it asks nothing more.
  - A checkout: the branch it left is checked out again, or the commit when HEAD was detached there.
- **Walking back.** The undo's own move is written with `GIT_REFLOG_ACTION=jazygit: undo`, read as
  `ReflogEntry.Action.Undo`. Each undo on top passes over one more operation, so pressing `z` again walks further back;
  any other new entry is what is undone next. A checkout written so reads `jazygit: undo` in the reflog tab, without
  its `moving from … to …`. Redo is left for later.
- **Refused**, with the reason in a dialog that `z` always opens: the first commit; an entry it cannot read, such as
  `am` or another tool's (it does not reach past it); an unfinished rebase, merge, cherry-pick, revert or bisect; a
  checkout whose branch is gone; a reflog that ends before the operation does; an operation longer than 1000 entries.
- **The dialog** names what is undone, the move (`main: a1b2c3d → 9f8e7d6`), the commits it takes off the branch and
  brings back, up to five each and how many more, what happens to the changes, and how many of the commits taken off
  the upstream already has.
- **Checked again on Enter**: when the newest entry of the reflog is no longer the one the dialog was read at, HEAD
  moved meanwhile and nothing is done.
- **In core**: `ReflogEntry.Action` reads `revert:` and the undo marker; `ResetMode.KEEP`; `Commits.moveHead`, a
  reset or checkout with a `GIT_REFLOG_ACTION`; `History.divergence` between two commits; and `History.reflog` of a
  branch.

## Consequences

- A regretted commit, amend, drop, squash, reword, rebase, merge, pull or reset is one key and Enter away from undone,
  also when it was run outside the app.
- What does not move HEAD is out of reach: deleting or renaming a branch, tags, stashes, pushes. Plan §4's snapshots
  stay the way to undo those, should they be wanted.
- Undo survives a restart, since the reflog does.
- Undoing commits already pushed leaves the branch behind its upstream; the dialog warns, and the remote is never
  touched.

Amended by ADR 220: a rebase without a matching finish in its branch's reflog is refused, not taken back to HEAD's
entry before it, and one that changed nothing is passed over.
