# 221. Undo refuses a rebase its branch's reflog does not reach back to

Date: 2026-12-01

## Context

ADR 220 asks a branch's reflog whether a rebase that ended where HEAD was before it moved the branch: a matching
`(finish)` there says it did, and none said it changed nothing, so undo passed over it. Undo reads the branch's newest
50 entries only, and reflog entries expire. A `(finish)` beyond what was read, or expired, was then taken for none: a
fast-forward of X run from another branch could be passed over, and undo would plan the other branch's move below it.
ADR 220 says such a rebase "is not undone"; the code passed over it.

## Decision

- **Three answers, not two.** A matching `(finish)` among the entries read: the rebase moved X. None, while one of the
  entries read is no newer than the rebase: it changed nothing, and undo passes over it. None, and every entry read is
  newer than the rebase, or there are none: what it did is not known, and undo refuses with "Undo cannot find where X
  was before the rebase".
- **"No newer than", not "older than"**: git writes a rebase and the commit before it within the same second often
  enough, and the acceptance tests run it at a fixed time.

## Consequences

- A rebase is passed over only when X's reflog shows it changed nothing; when it cannot tell, undo says so.
- A branch whose newest 50 entries were all written in the same second as the rebase is misread; that does not
  happen in practice.
