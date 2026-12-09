# 225. What the views draw with is `kernel-toolkit`

Date: 2026-12-09

## Context

`kernel-ui` held two kinds of code. One draws a `Model`: the shell, the panes, the widgets of the popups, the keymap,
the content kinds. The other knows no model at all. It holds the lookup of the text (`i18n`), the themes (`theme`),
the editing of a line of text (`edit`), and Markdown with pictures in a terminal (`markdown`, about 1,800 lines). It
also holds the width, wrapping and times of text (part of `text`). Not one class of the second kind imported
`kernel-state` or the core, but only `UiArchitectureTest` kept it so, and only as far as its slices went.

## Decision

- **`kernel-toolkit`, below `kernel-ui`, holds what the views draw with that knows no model**, root package
  `kernel.toolkit`: `i18n`, `theme` (with the stylesheets of the themes), `edit`, `markdown`, and the half of
  `text` that knows no model (`TextWidth`, `WordWrap`, `Rows`, `TimeText`, `ShownTime`, `HomeDir`). It uses
  `kernel-settings` (the name of a theme), `lib-image`, TamboUI and commonmark, never `kernel-state` or the core:
  the compiler now keeps it so.
- **The texts that phrase the model stay in `ui.text`**: `ErrorText`, `NoticeText`, `InProgressText` and
  `Placeholders` read the state.
- **The toolkit's text is its own bundle**, `toolkit.*`: the ages (`branches.age.*` before) and the placeholders of
  a picture in Markdown (`markdown.image*` before).
- **`Messages` looks up the views' bundle by name**, as it does every module's, and goes without it where it is not
  on the classpath, as in the toolkit's own tests. The tests of how `Messages` finds the views' bundle and the probe
  bundles stay in `kernel-ui`, where those bundles are.
- For the rules of the application, the toolkit counts as part of the views, as it did inside `kernel.ui`.
- Not: moving `widgets` too. Its dialogs and lists read the popups and the model (`Popup`, `PopupMsg`,
  `ListCursor`), which would have to move below the state first.

## Consequences

- A change to the state no longer rebuilds what draws Markdown or edits text, and their tests run without a model.
- The imports of `Messages`, `Theme`, the line editor and the Markdown classes change package, in every module that
  draws.
- `widgets` can follow once the popup values it reads live below `kernel-state`.
