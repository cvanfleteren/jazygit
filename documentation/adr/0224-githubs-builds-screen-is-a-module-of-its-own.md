# 224. GitHub's builds screen is a module of its own

Date: 2026-12-08

## Context

`features-github` had grown to some 24,000 lines in 28 packages: twice any other module, and one feature, one part
(`GitHubState`) and one error set. Its packages fall into clusters that barely use each other. The builds screen
(ADR 212: `builds`, `builds.screen`, `builds.content` and its two panes, about 4,000 lines) is the most separate.
Nothing else in GitHub uses it, and it uses only a few things of GitHub: gh as the repository's account
(`GitHubServices`), gh's failure (`GitHubFailure`), GitHub's id (`GitHubId`), the failed build a forge hands on
(`FailedBuilds`), and two questions to `GitHubState`: whether a remote branch may be on GitHub, and the pull request
of a branch.

Splitting it from the bottom (a `github-base` module that builds and GitHub both use) would mean moving the services,
the failure, the id and a port to `GitHubState` down first. Splitting it from the top needs none of that, but a
feature listed apart from GitHub's would detect GitHub on its own, or be on while GitHub is off.

## Decision

- **The builds screen moves to `features-github-builds`**, root package `features.githubbuilds`, above
  `features-github`, which it uses. Its packages are those of `github.builds` (`screen`, `content`) and a `panes`
  package with the two panes, their screen and `RunRows`. `failed` stays in GitHub, as its checks use it.
- **It is a feature of its own, `GitHubBuildsFeature`, listed in `Features.ALL` after GitHub's**, and is **a part
  of GitHub's feature**: `Feature.partOf(GitHubId.ID)`. That is a new, general builder method. The feature is on and
  off with the feature it is a part of, its keys are that one's, and `--without github` leaves it out too. It detects
  nothing itself: `Feature.Applying` keeps its `detect` as an `Option`, empty for a part.
- **Its text is its own bundle**, `githubbuilds.*`, as `Messages` finds a bundle by the first part of a key. The two
  keys GitHub's code names too (`github.status.read.*`) stay in GitHub's bundle.
- **GitHub is deleted with the new module too.** `ForgesDeletableTest` lists a forge's features as several classes,
  and the forge's packages and modules include those of the builds.
- Not: a `github-base` module below both, for the reason above. It is the way to split the clusters that GitHub's
  own packages use (the pull request, the stack, the review), and may come with them.

## Consequences

- The builds screen's key (`B`) is listed after GitHub's keys in a panel's help, not among them.
- `features-github` no longer names the builds; its feature wires one screen fewer.
- The settings the builds screen keeps (`ui.builds-width`, `ui.builds-heights`) keep their names: what users saved
  still reads.
- Another part of GitHub, or of Forgejo, can move to a module of its own the same way, if it sits on top of its
  forge as the builds do.
