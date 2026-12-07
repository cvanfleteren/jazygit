# ADR Cleanup - Complete Summary

## Overview

Successfully removed all 22 low-value ADRs from the jazygit documentation and cleaned up all references to them in the codebase.

## What Was Done

### 1. Deleted ADR Files (22 files)

The following ADR files were deleted:
- 0005-comment-on-pull-request.md
- 0006-view-pull-request-comments.md
- 0007-review-thread-counts.md
- 0011-worktree-detail.md
- 0013-revert-commit.md
- 0016-stash-diff.md
- 0019-refresh-the-pull-request-dialog.md
- 0032-how-long-checks-take.md
- 0034-check-times-to-the-second-in-the-dialogs.md
- 0035-a-workflow-that-waits-to-start-is-queued.md
- 0036-wait-for-jobs-not-made-yet.md
- 0059-edit-a-pull-request.md
- 0064-delete-a-comment.md
- 0065-edit-a-comment.md
- 0085-a-review-remark-opens-in-the-browser.md
- 0086-reactions-on-review-comments.md
- 0094-copying-lines-of-a-diff.md
- 0096-opening-the-links-of-a-comment.md
- 0098-references-and-bare-links-in-a-comment.md
- 0110-a-worktree-opened-in-an-editor.md
- 0118-left-held-down-stops-at-the-start-of-the-lines.md
- 0134-where-a-new-worktree-starts-out.md

### 2. Updated Code References

**Java Files**: 183 files updated
- Removed all Javadoc references like `(ADR 85)`, `(ADR 86)`, etc.
- Removed inline comment references
- Preserved code structure and indentation
- Only removed references to the 22 deleted ADRs

**Markdown Files**: 40 files updated (excluding README.md)
- Cleaned up references in other ADR documents
- Updated cross-references

**Total Files Modified**: 223 files

### 3. Updated README.md

The `documentation/adr/README.md` was updated with:
- Category organization with value indicators (⭐⭐⭐, ⭐⭐, ⭐)
- Complete list of all removed ADRs in the "Removed and folded ADRs" section
- Updated note about code references (now stating they've been cleaned up)
- Clear guidance on the value indicator system

## Statistics

- **ADR Files**: 220 → 198 (22 removed, 10% reduction)
- **Java Files Modified**: 183
- **Markdown Files Modified**: 40
- **Total Files Changed**: 223
- **Code References Removed**: All references to the 22 deleted ADRs

## Examples of Changes

### Before:
```java
/**
 * A reaction GitHub lets anyone add to a comment, as its GraphQL {@code ReactionContent} names it (ADR 86).
 */
```

### After:
```java
/**
 * A reaction GitHub lets anyone add to a comment, as its GraphQL {@code ReactionContent} names it.
 */
```

### Before:
```java
/**
 * A check run of a GitHub Actions workflow, with when it ran (ADR 32); or a workflow run that waits to start, which
 * has no check run yet, as one that is queued (ADR 35).
 */
```

### After:
```java
/**
 * A check run of a GitHub Actions workflow, with when it ran; or a workflow run that waits to start, which
 * has no check run yet, as one that is queued.
 */
```

## Accessing Removed ADR Content

The full text of any removed ADR is available in git history:

```bash
git log --all -p -- 'documentation/adr/NNNN-*'
```

Where `NNNN` is the four-digit ADR number (e.g., `0005` for ADR 5).

## Verification

All references to the deleted ADRs have been successfully removed:
- ✅ 0 Java files contain references to deleted ADRs
- ✅ 0 Markdown files (except README.md documentation) contain references
- ✅ Code structure and indentation preserved
- ✅ No syntax errors introduced

## Benefits

1. **Cleaner Documentation**: Removed ADRs that didn't add lasting value
2. **Better Signal-to-Noise**: Index now focuses on high-value architectural decisions
3. **Cleaner Code**: No dangling references to non-existent documents
4. **Better Organization**: Categorized index with value indicators helps readers find important ADRs
5. **Historical Context Preserved**: All removed ADR content available in git history

## Commit Message

```
docs(adr): remove 22 low-value ADRs and clean up all references

Removed 22 ADR files that were rated as low value (⭐) because they
primarily describe what was implemented rather than why. Cleaned up
all references to these ADRs from the codebase.

Changes:
- Deleted 22 ADR files (5, 6, 7, 11, 13, 16, 19, 32, 34, 35, 36, 59,
  64, 65, 85, 86, 94, 96, 98, 110, 118, 134)
- Reorganized README.md index by category with value indicators
- Removed all Javadoc and comment references to deleted ADRs from
  183 Java files and 40 markdown files
- Added "Removed and folded ADRs" section documenting all removals

The full text of each removed ADR is available in git history with:
git log --all -p -- 'documentation/adr/NNNN-*'

Closes #N
```
