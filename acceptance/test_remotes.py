"""Pushing and pulling branches, and working with the remote branches: checking them out and deleting them."""

import time

from harness import Git


def published(repo, origin):
    """Main with one commit, and a branch feature with one more, both pushed to origin, which they track."""
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("push", "--set-upstream", "origin", "main")
    repo("switch", "--create", "feature")
    repo.commit("Add feature", **{"feature.txt": "feature\n"})
    repo("push", "--set-upstream", "origin", "feature")
    repo("switch", "main")


def test_push_a_branch_without_upstream_to_origin(repo, origin, jazygit):
    published(repo, origin)
    repo("switch", "--create", "new")
    repo.commit("Add new", **{"new.txt": "new\n"})
    ui = jazygit()

    ui.branches.push("new")

    assert origin("rev-parse", "new") == repo("rev-parse", "new")
    assert repo.upstream("new") == "origin/new"
    assert repo.sync("new") == ""


def test_push_a_branch_under_another_name(repo, origin, jazygit):
    published(repo, origin)
    repo("switch", "--create", "local-name")
    repo.commit("Add new", **{"new.txt": "new\n"})
    ui = jazygit()

    ui.branches.push("local-name", upstream="origin shared-name")

    assert origin("rev-parse", "shared-name") == repo("rev-parse", "local-name")
    assert origin.branches() == ["feature", "main", "shared-name"]
    assert repo.upstream("local-name") == "origin/shared-name"


def test_push_commits_to_the_upstream(repo, origin, jazygit):
    published(repo, origin)
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.commit("Add three", **{"three.txt": "three\n"})
    ui = jazygit()

    ui.branches.push("main")

    assert origin.subjects("main") == ["Add three", "Add two", "Add one"]
    assert repo.sync("main") == ""


def test_shift_p_pushes_the_checked_out_branch_from_another_pane(repo, origin, jazygit):
    published(repo, origin)
    repo.commit("Add two", **{"two.txt": "two\n"})
    ui = jazygit()
    ui.files.focus()

    ui.changing_repo("main to be pushed", lambda: ui.app.press("P"))

    assert origin.subjects("main") == ["Add two", "Add one"]
    assert repo.sync("main") == ""


def test_p_pulls_the_checked_out_branch_from_another_pane(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    ui = jazygit()
    ui.files.focus()

    ui.changing_repo("main to be pulled", lambda: ui.app.press("p"))

    assert repo.subjects() == ["Add theirs", "Add one"]
    assert repo.sync("main") == ""


def test_push_a_branch_that_is_not_checked_out(repo, origin, jazygit):
    published(repo, origin)
    repo("switch", "feature")
    repo.commit("Add more", **{"more.txt": "more\n"})
    repo("switch", "main")
    ui = jazygit()

    ui.branches.push("feature")

    assert origin.subjects("feature") == ["Add more", "Add feature", "Add one"]
    assert repo.current_branch() == "main"


def test_force_push_a_rewritten_branch(repo, origin, jazygit):
    published(repo, origin)
    repo("switch", "feature")
    repo("commit", "--amend", "--message", "Add the feature")
    repo("switch", "main")
    ui = jazygit()

    ui.branches.force_push("feature")

    assert origin.subjects("feature") == ["Add the feature", "Add one"]
    assert repo.sync("feature") == ""


def test_pull_what_was_fetched(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    repo("fetch")
    ui = jazygit()

    ui.branches.pull("main")

    assert repo.subjects() == ["Add theirs", "Add one"]
    assert (repo.path / "theirs.txt").read_text() == "theirs\n"
    assert repo.sync("main") == ""


def test_pull_fetches_what_was_not_fetched_yet(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    ui = jazygit()

    ui.branches.pull("main")

    assert repo.subjects() == ["Add theirs", "Add one"]


def test_pull_rebases_local_commits_onto_the_upstream(repo, origin, clone, jazygit):
    published(repo, origin)
    repo("config", "pull.rebase", "true")
    teammate = clone()
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    repo.commit("Add mine", **{"mine.txt": "mine\n"})
    repo("fetch")
    ui = jazygit()

    ui.branches.pull("main")

    assert repo.subjects() == ["Add mine", "Add theirs", "Add one"]
    assert repo.sync("main") == "ahead 1"


def diverged(repo, origin, clone):
    """Main with a commit of its own and one of a teammate, fetched, with no setting for how to pull."""
    published(repo, origin)
    teammate = clone()
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    repo.commit("Add mine", **{"mine.txt": "mine\n"})
    repo("fetch")
    assert "pull." not in repo("config", "--list")


def test_pull_of_a_diverged_branch_without_a_setting_asks_and_rebases_when_told_to(repo, origin, clone, jazygit):
    diverged(repo, origin, clone)
    ui = jazygit()

    ui.branches.pull("main", by="rebase")

    assert repo.subjects() == ["Add mine", "Add theirs", "Add one"]
    assert repo.sync("main") == "ahead 1"
    assert repo.in_progress() is None
    assert "pull." not in repo("config", "--list")


def test_pull_of_a_diverged_branch_without_a_setting_asks_and_merges_when_told_to(repo, origin, clone, jazygit):
    diverged(repo, origin, clone)
    ui = jazygit()

    ui.branches.pull("main", by="merge")

    assert repo.subjects()[1:] == ["Add mine", "Add theirs", "Add one"]
    assert repo("rev-list", "--merges", "--count", "HEAD") == "1"
    assert repo.sync("main") == "ahead 2"
    assert "pull." not in repo("config", "--list")


def test_pull_of_a_diverged_branch_can_save_rebasing_so_the_next_pull_is_not_asked(repo, origin, clone, jazygit):
    diverged(repo, origin, clone)
    ui = jazygit()

    ui.branches.pull("main", by="rebase and save")

    assert repo.subjects() == ["Add mine", "Add theirs", "Add one"]
    assert repo("config", "--local", "pull.rebase") == "true"
    teammate = clone("other teammate")
    teammate.commit("Add more of theirs", **{"more.txt": "more\n"})
    teammate("push")
    repo("fetch")
    ui.branches.pull("main")
    assert repo.subjects() == ["Add mine", "Add more of theirs", "Add theirs", "Add one"]


def test_pull_of_a_diverged_branch_can_save_merging(repo, origin, clone, jazygit):
    diverged(repo, origin, clone)
    ui = jazygit()

    ui.branches.pull("main", by="merge and save")

    assert repo("rev-list", "--merges", "--count", "HEAD") == "1"
    assert repo("config", "--local", "pull.rebase") == "false"


def test_pull_of_a_diverged_branch_without_a_setting_changes_nothing_when_cancelled(repo, origin, clone, jazygit):
    diverged(repo, origin, clone)
    main = repo("rev-parse", "main")
    ui = jazygit()

    ui.branches.try_to_pull("main")
    ui.app.wait_for("Pull 'main', which has diverged")
    ui.app.press("escape")

    ui.app.wait_gone("which has diverged")
    assert repo("rev-parse", "main") == main
    assert repo.in_progress() is None


def test_pull_of_a_branch_that_only_looks_ahead_asks_once_the_pull_found_it_diverged(repo, origin, clone, jazygit):
    published(repo, origin)
    repo.commit("Add mine", **{"mine.txt": "mine\n"})
    ui = jazygit()
    # A teammate pushes after the app last looked: the app only knows of the commit of ours.
    teammate = clone()
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")

    ui.branches.pull("main", by="rebase")

    assert repo.subjects() == ["Add mine", "Add theirs", "Add one"]
    assert repo.in_progress() is None


def test_pull_of_a_diverged_branch_without_a_setting_stops_on_conflicts_for_the_user(repo, origin, clone, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("push", "--set-upstream", "origin", "main")
    teammate = clone()
    teammate.commit("Change one, theirs", **{"one.txt": "theirs\n"})
    teammate("push")
    repo.commit("Change one, mine", **{"one.txt": "mine\n"})
    repo("fetch")
    ui = jazygit()

    ui.branches.pull("main", by="rebase")

    assert repo.in_progress() == "rebase"
    assert repo.conflicts() == ["one.txt"]


def test_pull_of_a_diverged_branch_with_a_setting_does_not_ask(repo, origin, clone, jazygit):
    diverged(repo, origin, clone)
    repo("config", "pull.rebase", "false")
    ui = jazygit()

    ui.branches.pull("main")

    assert repo.subjects()[1:] == ["Add mine", "Add theirs", "Add one"]
    assert repo.sync("main") == "ahead 2"


def test_pull_a_branch_that_is_not_checked_out_fast_forwards_it(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate("switch", "feature")
    teammate.commit("Add more", **{"more.txt": "more\n"})
    teammate("push")
    repo("fetch")
    ui = jazygit()

    ui.branches.pull("feature")

    assert repo.subjects("feature") == ["Add more", "Add feature", "Add one"]
    assert repo.current_branch() == "main"
    assert not (repo.path / "more.txt").exists()


def test_pull_refuses_to_fast_forward_a_branch_with_unpushed_commits(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate("switch", "feature")
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    repo("switch", "feature")
    repo.commit("Add mine", **{"mine.txt": "mine\n"})
    repo("switch", "main")
    repo("fetch")
    ui = jazygit()

    ui.branches.try_to_pull("feature")

    ui.app.wait_for("Cannot fast-forward branch feature: it has commits that are not pushed")
    assert repo.subjects("feature") == ["Add mine", "Add feature", "Add one"]


def test_pull_a_branch_without_upstream(repo, origin, jazygit):
    published(repo, origin)
    repo("branch", "local-only")
    ui = jazygit()

    ui.branches.try_to_pull("local-only")

    ui.app.wait_for("Branch local-only has no upstream")


def test_a_branch_whose_upstream_was_deleted_is_gone(repo, origin, clone, jazygit):
    published(repo, origin)
    clone()("push", "origin", "--delete", "feature")
    repo("fetch", "--prune")
    ui = jazygit()

    ui.branches.try_to_pull("feature")

    assert ui.branches.shows_gone("feature")
    ui.app.wait_for("Branch feature has no upstream anymore: origin/feature was deleted on the remote")
    assert repo.sync("feature") == "gone"


def test_checkout_a_remote_branch_creates_a_local_branch_that_follows_it(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate("switch", "--create", "theirs")
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push", "--set-upstream", "origin", "theirs")
    repo("fetch")
    ui = jazygit()

    ui.branches.checkout_remote("origin/theirs")

    assert repo.current_branch() == "theirs"
    assert repo.upstream("theirs") == "origin/theirs"
    assert repo.subjects() == ["Add theirs", "Add one"]


def test_checkout_a_remote_branch_that_a_local_branch_follows(repo, origin, jazygit):
    published(repo, origin)
    ui = jazygit()

    ui.branches.checkout_remote("origin/feature")

    assert repo.current_branch() == "feature"
    assert repo.branches() == ["feature", "main"]


def test_checkout_a_remote_branch_whose_name_is_taken(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate("switch", "--create", "topic")
    teammate.commit("Add their topic", **{"topic.txt": "theirs\n"})
    teammate("push", "--set-upstream", "origin", "topic")
    repo("fetch")
    repo("branch", "topic")
    ui = jazygit()

    ui.branches.checkout_remote("origin/topic", name="their-topic")

    assert repo.current_branch() == "their-topic"
    assert repo.upstream("their-topic") == "origin/topic"
    assert repo.subjects() == ["Add their topic", "Add one"]
    assert repo.upstream("topic") == ""


def test_delete_a_remote_branch(repo, origin, jazygit):
    published(repo, origin)
    ui = jazygit()

    ui.branches.delete_remote("origin/feature")

    assert origin.branches() == ["main"]
    assert repo.remote_branches() == ["origin/main"]
    # The local branch stays, and shows its upstream is gone.
    assert repo.branches() == ["feature", "main"]
    ui.branches.select("feature")
    assert ui.branches.shows_gone("feature")


def test_the_default_branch_is_not_deleted_on_the_remote(repo, origin, jazygit):
    published(repo, origin)
    ui = jazygit()

    ui.branches.try_to_delete_remote("origin/main")

    ui.app.wait_for("main is the default branch and cannot be deleted")
    assert origin.branches() == ["feature", "main"]


def test_delete_a_branch_on_the_remote_only(repo, origin, jazygit):
    published(repo, origin)
    ui = jazygit()

    ui.branches.delete("feature", where="remote")

    assert origin.branches() == ["main"]
    assert repo.branches() == ["feature", "main"]


def test_delete_a_branch_locally_and_on_the_remote(repo, origin, jazygit):
    published(repo, origin)
    ui = jazygit()

    ui.branches.delete("feature", where="both")

    assert origin.branches() == ["main"]
    assert repo.branches() == ["main"]
    assert repo.remote_branches() == ["origin/main"]


def test_reset_the_checked_out_branch_onto_its_upstream(repo, origin, jazygit):
    published(repo, origin)
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.commit("Add three", **{"three.txt": "three\n"})
    ui = jazygit()

    ui.branches.reset_onto_upstream("hard")

    assert repo.subjects() == ["Add one"]
    assert repo("status", "--porcelain") == ""


def test_soft_reset_onto_the_upstream_keeps_the_changes_staged(repo, origin, jazygit):
    published(repo, origin)
    repo.commit("Add two", **{"two.txt": "two\n"})
    ui = jazygit()

    ui.branches.reset_onto_upstream("soft")

    assert repo.subjects() == ["Add one"]
    assert repo("diff", "--cached", "--name-only") == "two.txt"


def test_mixed_reset_onto_the_upstream_keeps_the_changes_unstaged(repo, origin, jazygit):
    published(repo, origin)
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.commit("Change one", **{"one.txt": "one\nchanged\n"})
    ui = jazygit()

    ui.branches.reset_onto_upstream("mixed")

    assert repo.subjects() == ["Add one"]
    assert repo("rev-parse", "main") == repo("rev-parse", "origin/main")
    assert repo.status() == {"one.txt": " M", "two.txt": "??"}
    assert repo.read("one.txt") == "one\nchanged\n"


def test_hard_reset_onto_the_upstream_discards_the_uncommitted_changes_once_confirmed(repo, origin, jazygit):
    published(repo, origin)
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.write("one.txt", "one\nuncommitted\n")
    ui = jazygit()

    # Asks once more, as it discards them.
    ui.branches.reset_onto_upstream("hard")

    assert repo.subjects() == ["Add one"]
    assert repo.read("one.txt") == "one\n"
    assert repo.status() == {}


def made_from_main(repo, origin):
    """Published, and a branch new with one commit, which git made follow origin/main, as it does for a branch made
    from a remote branch; it is not on the remote."""
    published(repo, origin)
    repo("switch", "--create", "new", "origin/main")
    repo.commit("Add new", **{"new.txt": "new\n"})
    repo("switch", "main")


def test_set_the_upstream_of_a_branch_that_follows_main(repo, origin, jazygit):
    made_from_main(repo, origin)
    repo("push", "origin", "new")
    assert repo.upstream("new") == "origin/main"
    assert repo.sync("new") == "ahead 1"
    ui = jazygit()

    ui.branches.set_upstream("new")

    assert repo.upstream("new") == "origin/new"
    assert repo.sync("new") == ""
    # The pane's ahead and behind follow the new upstream.
    assert ui.branches.shows_branches()


def test_set_the_upstream_of_a_branch_to_another_branch(repo, origin, jazygit):
    made_from_main(repo, origin)
    ui = jazygit()

    ui.branches.set_upstream("new", "origin feature")

    assert repo.upstream("new") == "origin/feature"
    assert repo.sync("new") == "ahead 1, behind 1"


def test_set_the_upstream_of_a_branch_to_one_that_is_not_there_is_refused(repo, origin, jazygit):
    made_from_main(repo, origin)
    ui = jazygit()

    ui.branches.try_to_set_upstream("new", "origin nope")

    ui.app.wait_for("There is no branch origin/nope on the remote as last fetched: fetch first")
    assert repo.upstream("new") == "origin/main"


def test_set_the_upstream_of_a_branch_whose_upstream_was_deleted(repo, origin, clone, jazygit):
    published(repo, origin)
    clone()("push", "origin", "--delete", "feature")
    repo("fetch", "--prune")
    assert repo.sync("feature") == "gone"
    ui = jazygit()

    ui.branches.set_upstream("feature", "origin main")

    assert repo.upstream("feature") == "origin/main"
    assert repo.sync("feature") == "ahead 1"


def test_setting_the_upstream_is_disabled_without_a_remote(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    ui = jazygit()
    ui.branches.select("main")

    ui.app.press("u")
    ui.app.wait_for("Upstream options for")
    ui.app.press("s")

    # The choice is disabled: the dialog stays open, and no question about the upstream comes.
    time.sleep(1)
    screen = ui.app.text()
    assert "(s) set upstream" in screen
    assert "Upstream of" not in screen


def test_unset_the_upstream_of_a_branch(repo, origin, jazygit):
    made_from_main(repo, origin)
    ui = jazygit()

    ui.branches.unset_upstream("new")

    assert repo.upstream("new") == ""


def test_unset_the_upstream_of_a_branch_whose_upstream_was_deleted(repo, origin, clone, jazygit):
    published(repo, origin)
    clone()("push", "origin", "--delete", "feature")
    repo("fetch", "--prune")
    ui = jazygit()

    ui.branches.unset_upstream("feature")

    assert repo.upstream("feature") == ""
    assert repo.sync("feature") == ""


def test_a_branch_without_upstream_has_none_to_unset(repo, origin, jazygit):
    published(repo, origin)
    repo("switch", "--create", "local-only")
    repo("switch", "main")
    ui = jazygit()

    ui.branches.try_to_unset_upstream("local-only")

    # The choice is disabled: pressing it neither closes the dialog nor tells the branch has no upstream.
    time.sleep(1)
    screen = ui.app.text()
    assert "(u) unset upstream" in screen
    assert "has no upstream" not in screen
    assert repo.upstream("local-only") == ""


def test_rename_a_branch_keeps_its_upstream(repo, origin, jazygit):
    published(repo, origin)
    ui = jazygit()

    ui.branches.rename("feature", "feat", where="local")

    assert repo.branches() == ["feat", "main"]
    assert repo.upstream("feat") == "origin/feature"
    assert origin.branches() == ["feature", "main"]


def test_rename_a_branch_on_the_remote_too_leaves_its_unpushed_commits_unpushed(repo, origin, jazygit):
    published(repo, origin)
    pushed = origin("rev-parse", "feature")
    repo("switch", "feature")
    repo.commit("Add unpushed", **{"unpushed.txt": "unpushed\n"})
    repo("switch", "main")
    ui = jazygit()

    ui.branches.rename("feature", "feat", where="remote")

    assert repo.branches() == ["feat", "main"]
    assert origin.branches() == ["feat", "main"]
    assert origin("rev-parse", "feat") == pushed
    assert repo.upstream("feat") == "origin/feat"
    assert repo.sync("feat") == "ahead 1"


def test_renaming_on_the_remote_onto_a_branch_there_leaves_the_remote_as_it_was(repo, origin, jazygit):
    published(repo, origin)
    repo("push", "origin", "main:feat")
    ui = jazygit()

    ui.branches.select("feature")
    ui.app.press("R")
    ui.enter_text("Rename branch feature", "feat")
    ui.confirm("Rename feature to feat", key="r")

    ui.app.wait_for("origin/feature was not renamed on the remote")
    assert repo.branches() == ["feat", "main"]
    assert repo.upstream("feat") == "origin/feature"
    assert origin.branches() == ["feat", "feature", "main"]
    assert origin("rev-parse", "feat") == origin("rev-parse", "main")


def test_a_branch_following_one_of_another_name_is_renamed_without_asking(repo, origin, jazygit):
    published(repo, origin)
    repo("branch", "--set-upstream-to", "origin/main", "feature")
    ui = jazygit()

    ui.branches.rename("feature", "feat")

    assert repo.branches() == ["feat", "main"]
    assert repo.upstream("feat") == "origin/main"
    assert origin.branches() == ["feature", "main"]


def test_pull_keeps_the_uncommitted_changes(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate.commit("Add two", **{"two.txt": "two\n"})
    teammate("push")
    repo.write("one.txt", "one\nuncommitted\n")
    repo.write("notes.txt", "untracked\n")
    ui = jazygit()

    ui.branches.pull("main")

    assert repo.subjects() == ["Add two", "Add one"]
    assert repo.read("one.txt") == "one\nuncommitted\n"
    assert repo.status() == {"one.txt": " M", "notes.txt": "??"}


def test_pull_of_a_diverged_branch_is_refused_when_only_fast_forwards_are_allowed(repo, origin, clone, jazygit):
    published(repo, origin)
    teammate = clone()
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    repo("config", "pull.ff", "only")
    repo.commit("Add mine", **{"mine.txt": "mine\n"})
    main = repo("rev-parse", "main")
    ui = jazygit()

    ui.branches.try_to_pull("main")

    ui.app.wait_for("Pulling branch main failed")
    assert repo("rev-parse", "main") == main
    assert repo.in_progress() is None
    assert repo.status() == {}


def test_pull_a_branch_checked_out_in_another_worktree_is_refused(repo, origin, clone, tmp_path, jazygit):
    published(repo, origin)
    repo("worktree", "add", str(tmp_path / "repo-feature"), "feature")
    teammate = clone()
    teammate("switch", "feature")
    teammate.commit("Add theirs", **{"theirs.txt": "theirs\n"})
    teammate("push")
    repo("fetch")
    feature = repo("rev-parse", "feature")
    ui = jazygit()

    ui.branches.try_to_pull("feature")

    # Fast-forwarding it here would leave that worktree with the commits as changes to undo.
    ui.app.wait_for("Fast-forwarding branch feature failed: it is checked out")
    assert repo("rev-parse", "feature") == feature
    assert not (tmp_path / "repo-feature" / "theirs.txt").exists()


def bare(tmp_path, env, name):
    """An empty bare repository, <name>.git."""
    path = tmp_path / f"{name}.git"
    path.mkdir()
    remote = Git(path, env)
    remote("init", "--bare", "--initial-branch=main")
    return remote


def test_push_a_branch_without_upstream_to_the_only_remote_whatever_it_is_called(repo, tmp_path, env, jazygit):
    remote = bare(tmp_path, env, "github")
    repo("remote", "add", "github", str(remote.path))
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("push", "--set-upstream", "github", "main")
    repo("switch", "--create", "new")
    repo.commit("Add new", **{"new.txt": "new\n"})
    ui = jazygit()

    ui.branches.push("new")

    assert remote("rev-parse", "new") == repo("rev-parse", "new")
    assert repo.upstream("new") == "github/new"


def test_in_a_fork_the_base_is_the_remote_that_is_checked_out_from_by_default(repo, tmp_path, env, jazygit):
    fork = bare(tmp_path, env, "fork")
    project = bare(tmp_path, env, "project")
    repo("remote", "add", "origin", str(fork.path))
    repo("remote", "add", "upstream", str(project.path))
    repo("config", "checkout.defaultRemote", "upstream")
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("push", "origin", "main")
    repo("push", "--set-upstream", "upstream", "main")
    repo("switch", "--create", "feature")
    repo.commit("Add two", **{"two.txt": "two\n"})
    # The project moved on, while the fork did not.
    checkout = tmp_path / "project-checkout"
    Git(tmp_path, env)("clone", str(project.path), str(checkout))
    teammate = Git(checkout, env)
    teammate.commit("Add three", **{"three.txt": "three\n"})
    teammate("push")
    repo("fetch", "upstream")
    ui = jazygit()

    ui.branches.rebase_on_base("upstream/main")

    assert repo.subjects() == ["Add two", "Add three", "Add one"]
    assert repo("rev-parse", "origin/main") != repo("rev-parse", "upstream/main")
