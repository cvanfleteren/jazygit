# 223. The rich view wraps long lines on words

Date: 2026-12-02

## Context

A line of the rich view (ADR 44) wider than its area is cut off at the area's edge, and the area scrolls sideways to
show the rest: the whole diff moves, and a long line is read a screenful at a time. Prose, a long string or a
minified file are read more easily wrapped.

The text area of TamboUI can wrap, but every index of the content area counts one drawn `Line` as one row: the stops
of the cursor (`Drawn.Stop`, ADR 60), the halves of the split view (ADR 139), the columns kept when it scrolls
sideways (ADR 147), what a search reads and tints (`Rows.Source`, ADR 126), a click and going to a line. A text area
that wrapped by itself would set each of them off by the rows it added.

## Decision

- **The rich view wraps a line wider than its area when `ui.diff-wrap` is on**, off by default, switched in the popup
  of the diff options and kept for the next session. It is drawn wrapped, as `RichDiff` draws it: a line wrapped is
  as many `Line`s, so each index stays one of rows.
- **It wraps on words**: after a run of spaces, the spaces kept at the end of the row, where they show as nothing.
  A word without spaces, as code often has (`Messages.get("changes.dialog.diffOptions.wrap")`), breaks after its last
  `.`, `(`, `,`, `/` or `-` that fits; a space is preferred when the row has one. Only a word without either is cut
  where the row ends, between characters, never inside one (`WordWrap`). The indentation of a line is no word to
  break after.
- **A row it wraps onto starts with `↪`** where the marker of the line is, after a gutter without numbers that keeps
  the rule, and the mark of a thread that covers the line. A changed line keeps its tint on each of its rows; the
  column of a version blamed (ADR 147) is blank beside them.
- **A line wrapped is one stop** of as many rows (`Mark.lines`), which the cursor tints all of, alone or in a range.
- **A search finds a match across rows.** The first row is searched in the whole text of its line; its source says
  where the text goes on in each row after it (`Rows.Source.wraps`), and a match is tinted in each row it is on.
- The view does not scroll sideways while it wraps, but for a bar wider than the area.
- A line is wrapped only when there are at least 20 columns for its code; narrower, it is cut off as before.
- **The unified view first.** The split view draws its rows unwrapped while the option is on, and the popup shows it
  disabled there and in the plain view, with the reason. Wrapping each half of a row is left to a later ADR.
- Not: TamboUI's own wrapping, for the reason above. Not: wrapping between any two characters, which cuts words for
  no reason.

## Consequences

- A diff is drawn anew when its area changes width while it wraps, as one split is (ADR 139).
- How many rows a line takes is worked out when its file is drawn, only for a line measured wider than a row.
- A match found on a row that a line wraps onto takes the cursor to the line, as any match does.
