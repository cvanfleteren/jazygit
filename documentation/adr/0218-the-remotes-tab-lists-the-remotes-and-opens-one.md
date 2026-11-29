# 218. The remotes tab lists the remotes, and opens one for its branches

Date: 2026-11-29

## Context

Nothing ran `git remote`: a remote could not be added, renamed, removed or pointed elsewhere without leaving the app,
so a repository made with `git init` never got one (#730). The branches pane's own "Remotes" tab (ADR 185, 189) was a
flat list of the remote-tracking branches of every remote, and a remote could only be fetched together with all the
others, in the background, where ssh may not ask for anything (ADR 150).

lazygit lists the remotes in that tab, and Enter on one lists its branches. It adds (`n`), edits the name and the URL
(`e`), removes (`d`) and fetches one (`f`) there. The branches pane already lists something in place of its tab and
goes back with Escape: the divergence of a branch, and the commits of a branch (ADR 23).

## Decision

- **The tab lists the remotes**, by name, each with the URL it fetches from below it; without any, it says that `n`
  adds one. Enter on a remote lists its remote-tracking branches in its place, as the tab listed all of them before,
  with the same keys; Escape goes back to the remotes. Enter on a branch lists its commits, and Escape from them goes
  back to the branches of the remote. Showing another tab closes the remote, as it closes the divergence and the
  commits of a branch. lazygit has the same levels; there is no flat list of every remote's branches any more.
- **Which remote is open is in the model**, `BranchesView.remote`, as the commits of a branch are: the updates close it
  when it is removed and follow it when it is renamed. The remotes list stays the pane's own (`RemotesList`), not a
  feature's tab, as the remote branches below it are what the checkout, the upstream and the files pane act on.
- **The remotes and their URLs are read with the branches**: the one `git config --get-regexp` of ADR 215 reads
  `remote.<name>.url` and `remote.<name>.pushurl` already; `RemoteSetup.addresses` now keeps them, the first of
  each, which git fetches from. A remote that only remote-tracking branches name, without configuration, is listed
  without a URL: git knows no such remote, so `d` deletes the branches left of it (`Remotes.removeLeftovers`), once
  confirmed, and `e` and `f` say that there is nothing to edit or fetch rather than run git.
- **A highlighted remote has no log**, so it is a `NoLog.Remote`, as a detached HEAD is (ADR 72): the content panel
  shows it from `RemoteSource` instead, its URL, its push URL when it has another one, how many branches it has, and
  whether it is the base remote (ADR 215) or the one pushed to by default.
- **A `RemoteFeature`** in `features-branches` (package `branches.remote`) binds the keys of the remotes, in a scope of
  the kernel, `Scopes.REMOTES`, and opens and closes a remote:
  - `n` **adds** one: its name, then its URL, in two text dialogs, as lazygit asks. The name starts as `origin` when
    the repository has no remote. A name git reads as an option, or with spaces, is refused before git runs, the dialog
    open with what was typed. The new remote is fetched right away, so that opening it lists its branches; when that
    fetch fails, the remote stays, and the failure says why.
  - `e` **edits** one: the same two dialogs, filled with its name and its URL. Only what changed runs:
    `git remote rename`, which moves its remote-tracking branches and the upstreams that name it, then
    `git remote set-url`.
  - `d` **removes** one, once confirmed. The question says what goes with it: its remote-tracking branches, and the
    upstream of the local branches that follow one of them; and when it is the base remote, that the base becomes
    another one. That stays allowed.
  - `f` **fetches** one, as the user asked for it: ssh may ask for a passphrase or about an unknown host, as for a push.
    It prunes as the background fetch does (ADR 58).
- **The new git calls are the `Remotes`'**: `add`, `rename`, `setUrl` and `remove` beside `list` and `urls`, and
  `fetchNow` beside `fetch`. Only adding and fetching talk to the remote; the others change the configuration, as
  `savePullMode` does, and need no new role of `Git`.
- **Every change is an operation**, so the repository is read again after it, the branches with the remotes and the
  base remote among them (ADR 215). An operation on the remotes changes what the forges read, as a push does.
- **Not yet**: the forges look for themselves in the remotes only when the repository is opened, so a GitHub remote
  added in the app shows pull requests once the repository is opened again. Nor lazygit's "add fork remote", which
  needs the forge to spell the fork's URL; a separate push URL, and `skipFetchAll`, are edited with `git config`.

## Consequences

- A repository from `git init` gets a remote, and a moved repository a new URL, without leaving the app.
- Reaching a remote branch takes one key more, Enter on its remote, as in lazygit.
- The remotes tab shows no times while it lists the remotes, only once a remote is open.
