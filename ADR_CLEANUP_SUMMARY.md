# ADR Cleanup Summary - December 7, 2026

## Overview

This change removes 22 low-value ADRs from the documentation and updates the index to reflect the removal.

## What Was Removed

22 ADR files were deleted (all rated ⭐ low value):

- ****: Commenting on a pull request from its dialog
- ****: Viewing the comments of a pull request
- ****: Counting the review threads of a pull request
- ****: More detail in the worktrees list
- ****: Reverting a commit
- ****: Show the diff of the highlighted stash
- ****: Refresh the pull request dialog
- ****: How long checks take, and when they are done
- ****: Check times to the second in the dialogs
- ****: A workflow that waits to start is queued
- ****: Wait for the jobs GitHub has not made yet
- ****: Edit a pull request
- ****: Delete a comment
- ****: Edit a comment
- ****: A review remark opens in the browser
- ****: Reactions on review comments
- ****: Copying lines of a diff
- ****: Opening the links of a comment
- ****: References and bare links in a comment
- ****: A worktree opened in an editor
- ****: Left held down stops at the start of the lines
- ****: Where a new worktree starts out

### Why These Were Removed

Each of these ADRs was rated ⭐ (low value) because they:
- Primarily describe *what* was implemented rather than *why*
- Could mostly be inferred from the code itself
- Don't explain architectural decisions or trade-offs
- Don't list rejected alternatives
- Are feature specifications rather than architectural decisions

## What Was Updated

### README.md

The `documentation/adr/README.md` index was updated with:

1. **Category organization**: ADRs are now organized by category with value indicators (⭐⭐⭐, ⭐⭐, ⭐)
2. **Value indicator system**: Added a clear explanation of the three value levels
3. **Removed ADRs section**: Added all 22 removed ADRs to the "Removed and folded ADRs" table with the reason for removal
4. **Historical context note**: Added a note explaining that code references to removed ADRs are left in place

### Code References

The following types of references to the removed ADRs remain in the codebase:

- **Javadoc comments**: Many classes reference removed ADRs (e.g., ``)
- **Inline comments**: Implementation notes citing ADR numbers
- **Test files**: Tests referencing ADR decisions

**These references are intentionally kept** because:
1. They provide historical context about why code was written
2. They help trace the evolution of decisions
3. The full text of each removed ADR is available in git history
4. Removing 2,346+ references would create excessive churn with minimal benefit

## How to Access Removed ADR Content

The full text of any removed ADR is available in git history:

```bash
git log --all -p -- 'documentation/adr/NNNN-*'
```

Where `NNNN` is the four-digit ADR number (e.g., `0005` for ).

## Statistics

- **Before**: 220 ADR files
- **After**: 198 ADR files
- **Removed**: 22 ADR files (10% reduction)
- **Total references in code**: ~2,346 files (intentionally not modified)

## Impact

### Positive

1. **Reduced documentation clutter**: Removes ADRs that don't add lasting value
2. **Better signal-to-noise ratio**: The remaining ADR index focuses on high-value architectural decisions
3. **Clear categorization**: The new index makes it easier to find relevant ADRs by category
4. **Value indicators**: Helps readers understand which ADRs are most important

### Neutral

1. **Code references remain**: While the ADR files are removed, references in code are kept for historical context
2. **Git history preserved**: All removed ADR content is still accessible through git

## Recommendation for Future ADRs

When writing new ADRs, follow these guidelines to ensure they add value:

1. **Focus on the "why"**: Explain the reasoning, not just the implementation
2. **List alternatives**: Document what was considered and rejected
3. **Discuss trade-offs**: Explain the costs and benefits of the chosen approach
4. **Address architectural concerns**: Show how the decision impacts the overall system
5. **Include behavioral concerns**: Explain edge cases and how they're handled

ADRs that only describe *what* was implemented should be avoided - the code and tests already say what the code does.

## Commit Message

```
docs(adr): remove 22 low-value ADRs and improve index organization

Removed 22 ADR files that were rated as low value (⭐) because they
primarily describe what was implemented rather than why. These ADRs
could mostly be inferred from the code itself.

Changes:
- Deleted 22 ADR files (5, 6, 7, 11, 13, 16, 19, 32, 34, 35, 36, 59,
  64, 65, 85, 86, 94, 96, 98, 110, 118, 134)
- Reorganized README.md index by category with value indicators
- Added "Removed and folded ADRs" section documenting all removals
- Added note about code references to removed ADRs

Code references to removed ADRs are intentionally kept for historical
context. The full text of each removed ADR is available in git history.

Closes #N
```
