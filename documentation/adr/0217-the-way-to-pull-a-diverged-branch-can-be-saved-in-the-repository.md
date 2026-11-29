# 217. The way to pull a diverged branch can be saved in the repository

Date: 2026-11-29

## Context

Pulling a diverged branch when neither `branch.<name>.rebase`, `pull.rebase` nor `pull.ff` is set asks whether to
rebase or merge, and that choice was for one pull only (#717). Someone who always rebases was then asked on every
diverged pull, in every repository, until they ran `git config` themselves. git's own refusal suggests setting
`pull.rebase` for this reason.

## Decision

- **Two more choices in the same popup**, not a checkbox: `R` "Rebase, and always rebase in this repository" and `M`
  "Merge, and always merge in this repository", next to `r` and `m`, which still pull this once. The popup is a
  one-key `ChoiceDialog`; a checkbox would need a toggle key and focus. Each choice's details name the setting it
  writes.
- **Saved as `pull.rebase`** (`true` or `false`), the setting git's message names, through `Remotes.savePullMode`.
  `pull.ff=only` is not offered: it refuses exactly the pull the popup is about.
- **In the repository's own configuration** (`git config --local`), as jazygit's other settings are (ADR 69, 70).
  jazygit writes nothing to the user's global configuration: a popup about one pull does not change every repository.
- **Saved first, then pulled**, as one operation (`PullCmd.Pull` with `saving`), its commands in the log. A save that
  fails stops the pull; a pull that fails after the save keeps the setting, which the user chose either way.
- Once saved, `pullConfigured` finds it, so later pulls of a diverged branch are not asked about.

## Consequences

- The popup has four choices instead of two.
- Undoing the choice is `git config --local --unset pull.rebase`; jazygit offers no way to unset it.
