# 216. The tags get a tab of the branches pane

Date: 2026-11-28

## Context

There was no way to work with tags (#725, wanted.md #7): `Tag` in `core-repo` was only the decoration of a commit in
the log, and nothing ran `git tag`. Releases, and checking out a version, need them.

The branches pane has the tabs of any pane, which features add after its own three (ADR 185, 189); the reflog is the
model of such a tab, in the commits pane (ADR 186). The base remote is what branches are compared with, and in a fork
it is the project, where one does not push (ADR 215).

## Decision

- **A tab of the branches pane**, "Tags", after the worktrees, from `TagFeature` in `features-branches` (in package
  `branches.tag`), through `BranchesPane.TABS`; its state is its own `Part`, `TagsView`. Its keys are in a scope of the
  kernel, `Scopes.TAGS`, so that the checkout and the copy bind theirs there too.
- **A role of its own**, `Tags` in `core-git` (`CliTags`): listing, creating and deleting, as `git tag` does. Pushing a
  tag and deleting it on a remote talk to the remote, so they are the `Remotes`' (`pushTag`, `deleteRemoteTag`), which
  carry the credentials and let ssh ask (ADR 150).
- **The list** is one `git for-each-ref --sort=-creatordate refs/tags`, newest first: an annotated tag by its tagger
  date, a lightweight one by its commit's. A `TagEntry` (in `core-repo`) has the tag, its commit (peeled through the
  tag object), the annotation of an annotated one (object, tagger, message) and the subject. A tag of a tree, a blob or
  another tag is left out. The tab is a table, as lazygit has it: the name, in a column as wide as the longest, then
  the subject.
- **Read only while shown**: when the tab is shown, and again after an operation, a fetch, a read of the log, and in
  another worktree; one read at a time, another after it when asked for meanwhile.
- **The log is read again** after a tag operation, for the tags it shows before the subject of their commit: the
  repository is read again after every operation, but the log only once HEAD moves, which a tag does not.
- **The content panel** shows the highlighted tag from what the list read, without another git process: its name,
  annotated by whom and when or lightweight, the full sha of its commit, and its message, or its commit's subject.
- **Creating** asks for the name, then the message: with one the tag is annotated
  (`git tag -a -m <message> --cleanup=whitespace`, so `#12` is no comment), without one lightweight
  (`git tag --no-sign`, so that `tag.gpgSign` does not make it annotated and open an editor). `n` in the tab tags HEAD;
  `T` tags the highlighted commit of the log, of the commits of a branch, or of an entry of the reflog. The name is
  checked as `git check-ref-format` would (`Tag.parse`), and refused before git runs, the dialog open with what was
  typed; a blank one keeps it open.
- **Every argument is safe** (ADR 40): `--` before the name, `refs/tags/<name>` in full where a ref is pushed or
  deleted on a remote, so a branch of the same name is never taken for it.
- **The remote** a tag is pushed to and deleted on is where git pushes the checked out branch, in git's own order:
  `branch.<name>.pushRemote`, else `remote.pushDefault`, else its upstream's remote; then `origin`, else the base
  remote (`TagRemote`). Not the base remote first, as the issue had it: in a fork that is the project. Nor the
  upstream's remote before `remote.pushDefault`: in a triangular fork, following the project and pushing to the fork,
  that is the project too. A remote that is not there is never picked. The push dialog names it; there is no picker.
- **Deleting** is a choice, as for a branch: here, on the remote, or both, the remote first, so a failure there leaves
  the local tag. With both, a tag the remote does not have counts as deleted there (`remote ref does not exist`, which
  some remotes say where others only warn), as nothing shows whether it was ever pushed. Without a remote, the choices
  on it stay, disabled, and say why. Pushing asks to confirm, naming the remote; without one it says so.
- **Checking out** a tag is checking out its commit, detached, as for a commit of the log (ADR 137), with the stash and
  worktree questions that has; `y` copies its commit's sha.
- **Not yet**: whether a tag is on the remote. Git keeps no remote-tracking tags, so only `git ls-remote` can tell,
  which talks to the network on every read and cannot ask for credentials in the background. Nor pushing all tags,
  renaming, or moving a tag.

## Consequences

- Tags can be listed, made, shared and checked out without leaving the app, and the log shows a new one at once, as
  the operation reads the repository again.
- Every `Git` has one more role, which `StubGit` stubs.
- A long list of tags costs one process each time the tab is read, and nothing while it is hidden.
