"""Undo of the last move of HEAD, read from its reflog, with z in the log and the reflog (ADR 219)."""


def staged(repo) -> list:
    return repo("diff", "--cached", "--name-only").splitlines()


def undo(ui, title):
    """Presses z in the commits pane and waits for the dialog titled {title}."""
    ui.app.focus("Commits")
    ui.app.press("z")
    ui.app.wait_for(title)


def test_undoing_a_commit_keeps_its_changes_staged_and_undoing_again_walks_back(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.commit("Add three", **{"three.txt": "three\n"})
    two = repo.short("HEAD~1")
    ui = jazygit()
    ui.app.wait_for("Add three")

    undo(ui, "Undo commit: Add three")
    ui.app.wait_for(f"main: {repo.short('HEAD')} → {two}")
    ui.app.wait_for("The changes in between stay staged.")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.subjects() == ["Add two", "Add one"], "Add three undone")
    assert staged(repo) == ["three.txt"]
    assert repo("reflog", "-1", "--format=%gs") == "jazygit: undo: updating HEAD"

    # The undo is passed over: the commit before is next.
    undo(ui, "Undo commit: Add two")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.subjects() == ["Add one"], "Add two undone")
    assert sorted(staged(repo)) == ["three.txt", "two.txt"]


def test_undoing_a_drop_brings_the_commit_back(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.commit("Add three", **{"three.txt": "three\n"})
    ui = jazygit()
    ui.commits.drop("Add two")
    assert repo.subjects() == ["Add three", "Add one"]

    # The rebase the drop ran is undone whole, back to before it started.
    undo(ui, "Undo rebase")
    ui.app.wait_for("Brings back 2 commits:")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.subjects() == ["Add three", "Add two", "Add one"], "the drop undone")
    assert repo.status() == {}


def test_undoing_a_commit_after_a_drop_then_walks_back_to_the_drop(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.commit("Add three", **{"three.txt": "three\n"})
    ui = jazygit()
    ui.commits.drop("Add two")
    repo.commit("Add four", **{"four.txt": "four\n"})
    ui.app.wait_for("Add four")

    undo(ui, "Undo commit: Add four")
    ui.app.press("enter")
    ui.app.eventually(lambda: repo.subjects() == ["Add three", "Add one"], "Add four undone")

    # The undo is now the newest entry of main's reflog too: the drop's finish is found below it.
    undo(ui, "Undo rebase")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.subjects() == ["Add three", "Add two", "Add one"], "the drop undone")


def test_a_rebase_run_from_another_branch_goes_back_to_where_its_own_branch_was(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("checkout", "-q", "-b", "feature")
    repo.commit("Add feature", **{"feature.txt": "feature\n"})
    feature = repo("rev-parse", "HEAD")
    repo("checkout", "-q", "main")
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo("checkout", "-q", "-b", "develop")
    repo.commit("Add develop", **{"develop.txt": "develop\n"})
    # It checks out main straight away: before its start in HEAD's reflog is develop's commit.
    repo("rebase", "-q", "main", "feature")
    ui = jazygit()
    ui.app.wait_for("Add feature")

    undo(ui, "Undo rebase")
    ui.app.wait_for(f"feature: {repo.short('HEAD')} → {repo.short(feature)}")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo("rev-parse", "feature") == feature, "feature back where it was")
    assert repo.subjects() == ["Add feature", "Add one"]


def test_a_fast_forward_run_from_another_branch_is_undone(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    one = repo("rev-parse", "HEAD")
    repo("branch", "feature")
    repo("checkout", "-q", "-b", "develop")
    repo.commit("Add develop", **{"develop.txt": "develop\n"})
    # feature moves to develop's commit, where HEAD already was: only feature's reflog shows the move.
    repo("rebase", "-q", "develop", "feature")
    ui = jazygit()
    ui.app.wait_for("Add develop")

    undo(ui, "Undo rebase")
    ui.app.wait_for(f"feature: {repo.short('HEAD')} → {repo.short(one)}")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo("rev-parse", "feature") == one, "feature back where it was")


def test_a_rebase_that_changed_nothing_is_passed_over_also_when_walking_back(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.commit("Add three", **{"three.txt": "three\n"})
    # Saved as it is: HEAD's reflog gets its start and finish, main's nothing.
    repo("-c", "sequence.editor=true", "rebase", "-q", "-i", "HEAD~1")
    ui = jazygit()
    ui.app.wait_for("Add three")

    undo(ui, "Undo commit: Add three")
    ui.app.press("enter")
    ui.app.eventually(lambda: repo.subjects() == ["Add two", "Add one"], "Add three undone")

    # The undo passes over Add three, and the rebase below it uses up no step.
    undo(ui, "Undo commit: Add two")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.subjects() == ["Add one"], "Add two undone")


def test_a_stash_on_top_is_passed_over(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo.write("one.txt", "changed\n")
    # git stash writes "reset: moving to HEAD", which left HEAD where it was.
    repo("stash", "-q")
    ui = jazygit()
    ui.app.wait_for("Add two")

    undo(ui, "Undo commit: Add two")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.subjects() == ["Add one"], "Add two undone")


def test_undoing_a_checkout_checks_out_again_the_branch_it_left(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("checkout", "-q", "-b", "feature")
    ui = jazygit()
    ui.app.wait_for("Add one")

    undo(ui, "Undo checkout: main → feature")
    ui.app.wait_for("Checks main out again.")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.current_branch() == "main", "main checked out again")


def test_undoing_a_reset_asks_how_to_reset_back(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.commit("Add two", **{"two.txt": "two\n"})
    repo("reset", "-q", "--hard", "HEAD~1")
    ui = jazygit()
    ui.app.wait_for("Add one")

    undo(ui, "Undo reset")
    # Keep, as the hard reset ran on a clean tree.
    ui.app.press("k")

    ui.app.eventually(lambda: repo.subjects() == ["Add two", "Add one"], "the reset undone")
    assert repo.read("two.txt") == "two\n"
    assert repo.status() == {}


def test_a_move_of_head_after_the_dialog_opened_is_not_undone(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.commit("Add two", **{"two.txt": "two\n"})
    ui = jazygit()
    ui.app.wait_for("Add two")
    undo(ui, "Undo commit: Add two")

    repo.commit("Add outside", **{"outside.txt": "outside\n"})
    ui.app.press("enter")

    ui.app.wait_for("HEAD moved after undo read the reflog")
    assert repo.subjects() == ["Add outside", "Add two", "Add one"]


def test_the_first_commit_is_not_undone(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    ui = jazygit()
    ui.app.wait_for("Add one")

    undo(ui, "Nothing to undo")

    ui.app.wait_for("The first commit has nothing before it to go back to.")
    ui.app.press("escape")
    assert repo.subjects() == ["Add one"]
