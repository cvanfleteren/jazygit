# Wanted features

Features to consider, roughly most valuable first.

## High impact (daily-driver gaps)

1. **Stage hunks and lines.** Only whole files can be staged today. Add a mode in the diff pane to stage or unstage
   one hunk or a range of lines using `git apply --cached`. A patch made from a diff that ignores whitespace (Ctrl+W)
   does not apply: stage from a diff read without `--ignore-all-space`, or refuse while whitespace is ignored, as
   lazygit does.
2. **Resolve conflicts in the app.** Pick ours or theirs per file, or open the file in `$EDITOR` (see TODO.md).
   - [x] Keep one side of a file (`o`, `t`, `r`), bring a conflict back (`u`), and ask before staging a file with
     conflict markers (ADR 198).
   - [ ] Show the plan of a rebase or cherry-pick: what is done, where it stopped, what comes next.
   - [ ] Open a file at its first conflict, and hand a file to `git mergetool`.
3. **Open in `$EDITOR`.** Suspend the TUI and open the file, or the commit message, in your editor. Conflict
   resolution and longer commit messages both need it, and it works around the missing word-editing keys in text
   fields.
   - [x] Open the selected file (`e` in the files pane).
   - [x] Edit the commit message in the editor from the commit and reword dialogs (Ctrl+O).
4. **Interactive rebase.** Move a commit up or down, and mark several commits for squash, fixup or drop in one pass.
   The single-commit versions exist; the next step is a batch "edit todo" view.
5. **Undo with the reflog.** A reflog view with "reset to here", plus an `undo` key that reverts the last operation
   the app ran, building on the command log.
   - [x] `z` undoes the last move of HEAD, read from the reflog: commit, amend, rebase, reset, checkout… (ADR 219).

## Medium

6. **Revert a commit** from the commits panel (revert is only handled as an in-progress state today).
7. **Tags.** The `Tag` model exists. Add a tags tab to create (lightweight or annotated), delete, push and check out
   tags.
   - [x] A Tags tab of the branches pane: list, create, delete here and on the remote, push, check out (ADR 216).
   - [ ] Show whether a tag is on the remote: only `git ls-remote` can tell, as git keeps no remote-tracking tags.
8. **File history and blame.** The log for the selected file (`git log --follow`), and maybe a blame view that jumps
   to the commit.
9. **Search commits.** Filter by message, author or path (`-S` for pickaxe), possibly reusing `ListFilter`.
10. **Commit graph.** `CommitGraph` exists in the model; draw the lanes in the commits panel if it doesn't yet.
11. **Diff options.** Ignoring whitespace is done (Ctrl+W, `DiffOptions`), and so is the rich view of the changes of
    the working tree, of a commit and of a stash, with line numbers and the changed words highlighted (Ctrl+D, ADR 44,
    ADR 47), its code coloured by its syntax (ADR 53), the amount of context (`{` and `}`, ADR 76), and more lines
    around one hunk (`[`, `]` and Enter on a marker, ADR 77), and the old and the new file side by side (`|`,
    ADR 139). Still to do: the rich view for the diff of a pull request. The pull request diff (`gh pr diff`) shows
    all whitespace; it could be filtered, or read with git when the branches are fetched.
    - **More of the syntax** in the rich view (ADR 53): a table in the settings from paths to languages, for the
      extensions a team makes up; more languages; the code in a fenced block of Markdown in its own language; Rust's
      raw strings, nested block comments, shell heredocs, and the expressions in Python's f-strings and Kotlin's
      templates.
    - **Act on the files of a commit** in the tree `F` opens (ADR 44): check a file out as it was in the commit, open
      it in the editor, or revert the changes of one file.
12. **Start from git's prepared message.** Fill the commit dialog from `MERGE_MSG` or `SQUASH_MSG` (see TODO.md).

## GitHub

13. **Create a PR** from the current branch, with base selection and draft or ready status (`gh pr create`).
14. **Check out someone else's PR** (`gh pr checkout`), possibly into a new worktree.
15. **CI check details and logs** for a failing check (`r` in the checks popup reruns the failed jobs, ADR 135; `e`
    opens the log of the check picked in an editor, ADR 160; left: rerunning one job, the logs and reruns from the
    builds of a branch, and showing a log in jazygit itself).
    - **More of the review remarks** in the diff of a pull request (ADR 55, ADR 60): a pending review, gathering
      comments to submit them with an approval or a request for changes (ADR 100 approves and asks for changes on their
      own; what is left: reading the viewer's pending review and showing its comments, writing the comments of the
      diff into it, submitting or dropping it, editing its comments, and a review that only comments); editing the text
      of a review (ADR 65);
      deleting the comments of others as an admin, from the comments popup (ADR 64); the diff, and its remarks, of a
      merged pull request, read against the commit it was merged with; the remarks in the preview of the pull requests
      screen, for a pull request of another repository.

## Nice to have

16. **Custom commands** defined in the TOML settings and bound to keys, with templated `{branch}` and `{sha}`
    placeholders.
17. **Bisect.** Mark commits good or bad from the commits panel and show bisect as an in-progress state.
18. **Compare two refs.** Mark one commit or branch, then diff it against another.
19. **Submodules.** List, update and enter them.
20. **Auto-refresh with a file watcher.** Reload status when the working tree changes outside the app.
21. **Build a patch from a commit.** Move selected files or hunks out of an old commit into the index or into a new
    commit.
