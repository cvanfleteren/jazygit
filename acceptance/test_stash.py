"""Stashing the changes, all or some of them, and looking at, applying, popping and dropping a stash."""


def test_selecting_a_stash_shows_what_it_stashed(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("one.txt", "one\nchanged\n")
    repo.write("new.txt", "brand new\n")
    repo("stash", "push", "--include-untracked", "--message", "older")
    repo.write("one.txt", "one\nnewer\n")
    repo("stash", "push", "--message", "newer")
    # The pane is as tall as its stashes, and with two rows the cursor's is not the only background.
    repo.write("one.txt", "one\nnewest\n")
    repo("stash", "push", "--message", "newest")
    ui = jazygit()

    ui.stash.select("older")

    screen = ui.app.text()
    assert "Branch: main" in screen
    assert "+changed" in screen
    # Its untracked file is part of it.
    assert "+brand new" in screen
    assert "+newer" not in screen


def test_stash_staged_unstaged_and_untracked_changes_under_a_name(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "one\n", "two.txt": "two\n"})
    repo.write("one.txt", "one\nstaged\n")
    repo("add", "one.txt")
    repo.write("two.txt", "two\nunstaged\n")
    repo.write("new.txt", "new\n")
    ui = jazygit()

    ui.files.stash("parser")

    assert repo.status() == {}
    assert repo.stashes() == ["parser"]
    assert repo("stash", "show", "--include-untracked", "--name-only").splitlines() == [
        "new.txt", "one.txt", "two.txt"]


def test_stash_keeping_staged_leaves_the_staged_changes_and_untracked_files(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "one\n", "two.txt": "two\n"})
    repo.write("one.txt", "one\nstaged\n")
    repo("add", "one.txt")
    repo.write("two.txt", "two\nunstaged\n")
    repo.write("new.txt", "new\n")
    ui = jazygit()

    ui.files.stash("parser", mode="keep staged")

    assert repo.status() == {"one.txt": "M ", "new.txt": "??"}
    assert repo.stashes() == ["parser"]
    assert repo("stash", "show", "--name-only").splitlines() == ["one.txt", "two.txt"]


def test_stash_staged_changes_leaves_the_unstaged_ones_in_the_tree(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "one\n", "two.txt": "two\n"})
    repo.write("one.txt", "one\nstaged\n")
    repo("add", "one.txt")
    repo.write("two.txt", "two\nunstaged\n")
    repo.write("new.txt", "new\n")
    ui = jazygit()

    ui.files.stash("parser", mode="staged")

    assert repo.status() == {"two.txt": " M", "new.txt": "??"}
    assert repo.stashes() == ["parser"]
    assert repo("stash", "show", "--name-only").splitlines() == ["one.txt"]


def test_stash_unstaged_changes_keeps_the_staged_ones_staged(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "1\n2\n3\n4\n5\n", "two.txt": "two\n"})
    head = repo("rev-parse", "HEAD")
    # A file with a staged and an unstaged edit on neighbouring lines, which git's own --staged cannot take
    # apart, and one with an unstaged change only.
    repo.write("one.txt", "1\nstaged\n3\n4\n5\n")
    repo("add", "one.txt")
    repo.write("one.txt", "1\nstaged\nunstaged\n4\n5\n")
    repo.write("two.txt", "two\nunstaged\n")
    repo.write("new.txt", "new\n")
    ui = jazygit()

    ui.files.stash("parser", mode="unstaged")

    assert repo.status() == {"one.txt": "M ", "new.txt": "??"}
    assert repo.read("one.txt") == "1\nstaged\n3\n4\n5\n"
    assert repo.stashes() == ["parser"]
    # The commit that held the staged changes for a moment is gone again.
    assert repo("rev-parse", "HEAD") == head
    stashed = repo("stash", "show", "--patch")
    assert "+unstaged" in stashed
    assert "+staged" not in stashed


def test_the_staged_choices_say_why_they_do_not_apply_when_nothing_is_staged(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("one.txt", "one\nchanged\n")
    ui = jazygit()

    ui.files.focus()
    ui.app.press("s")
    ui.app.wait_for("Stash staged changes")
    ui.app.press("down")
    ui.app.wait_for("Nothing is staged.")
    # The disabled choice does nothing: the choice stays open, and the next key chooses "all", whose name field
    # is still empty. Had "s" opened the name field, "a" would have been typed into it.
    ui.app.press("s")
    ui.app.press("a")
    ui.app.wait_for("name (optional)")
    assert "Stash staged changes" not in ui.app.text()
    ui.app.press("escape")
    ui.app.wait_gone("name (optional)")
    assert repo.stashes() == []


def test_stash_without_a_name_is_named_by_git(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("one.txt", "one\nchanged\n")
    ui = jazygit()

    ui.files.stash()

    assert repo.status() == {}
    assert repo.stashes() == ["WIP on main: " + repo.short("HEAD") + " Add one"]


def test_pop_a_stash_brings_its_changes_back_as_they_were_staged_and_removes_it(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "one\n", "two.txt": "two\n", "three.txt": "three\n"})
    repo.write("one.txt", "one\nolder\n")
    repo("stash", "push", "--message", "older")
    repo.write("two.txt", "two\nstaged\n")
    repo("add", "two.txt")
    repo.write("two.txt", "two\nstaged\nunstaged\n")
    repo.write("three.txt", "three\nunstaged\n")
    repo.write("new.txt", "new\n")
    repo("stash", "push", "--include-untracked", "--message", "newer")
    ui = jazygit()

    ui.stash.pop("newer")

    assert repo.stashes() == ["older"]
    assert repo.status() == {"two.txt": "MM", "three.txt": " M", "new.txt": "??"}
    assert repo("show", ":two.txt") == "two\nstaged"
    assert repo.read("two.txt") == "two\nstaged\nunstaged\n"


def test_pop_brings_staged_changes_back_unstaged_when_they_no_longer_apply_staged(repo, jazygit):
    repo.commit("Add eight lines", **{"one.txt": "1\n2\n3\n4\n5\n6\n7\n8\n"})
    repo.write("one.txt", "1\n2\n3\n4\nstaged\n6\n7\n8\n")
    repo("add", "one.txt")
    repo("stash", "push", "--message", "stashed")
    # A change two lines away: the staged change no longer applies to what is staged, but merges cleanly.
    repo.commit("Change line three", **{"one.txt": "1\n2\nlater\n4\n5\n6\n7\n8\n"})
    ui = jazygit()

    ui.stash.pop("stashed")

    assert repo.stashes() == []
    assert repo.status() == {"one.txt": " M"}
    assert repo.read("one.txt") == "1\n2\nlater\n4\nstaged\n6\n7\n8\n"


def test_pop_with_something_staged_brings_the_stash_back_unstaged_and_keeps_what_is_staged(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "one\n", "two.txt": "two\n"})
    repo.write("one.txt", "one\nstashed\n")
    repo("add", "one.txt")
    repo("stash", "push", "--message", "stashed")
    repo.write("two.txt", "two\nstaged\n")
    repo("add", "two.txt")
    ui = jazygit()

    ui.stash.pop("stashed")

    assert repo.stashes() == []
    assert repo.status() == {"one.txt": " M", "two.txt": "M "}
    assert repo.read("one.txt") == "one\nstashed\n"


def test_apply_a_stash_brings_its_changes_back_as_they_were_staged_and_keeps_it(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "one\n", "two.txt": "two\n"})
    repo.write("one.txt", "one\nstaged\n")
    repo("add", "one.txt")
    repo.write("two.txt", "two\nunstaged\n")
    repo.write("new.txt", "new\n")
    repo("stash", "push", "--include-untracked", "--message", "work")
    # Two stashes, so that the cursor's row is the only one on its background.
    repo.write("two.txt", "two\nother\n")
    repo("stash", "push", "--message", "other")
    ui = jazygit()

    ui.stash.apply("work")

    assert repo.stashes() == ["other", "work"]
    assert repo.status() == {"one.txt": "M ", "two.txt": " M", "new.txt": "??"}
    assert repo.read("two.txt") == "two\nunstaged\n"


def test_an_apply_that_conflicts_keeps_the_stash_and_leaves_the_conflicts_to_resolve(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("one.txt", "stashed\n")
    repo("stash", "push", "--message", "work")
    repo.commit("Change one", **{"one.txt": "committed\n"})
    ui = jazygit()

    ui.stash.try_to_apply("work")

    ui.app.wait_for("Applying the stash failed: CONFLICT")
    ui.app.press("enter")
    ui.app.wait_gone("╭Error")
    ui.caught_up()
    assert repo.stashes() == ["work"]
    assert repo.conflicts() == ["one.txt"]


def test_pop_an_older_stash_leaves_the_newer_one(repo, jazygit):
    repo.commit("Add files", **{"one.txt": "one\n", "two.txt": "two\n"})
    repo.write("one.txt", "one\nolder\n")
    repo("stash", "push", "--message", "older")
    repo.write("two.txt", "two\nnewer\n")
    repo("stash", "push", "--message", "newer")
    ui = jazygit()

    ui.stash.pop("older")

    assert repo.stashes() == ["newer"]
    assert repo.status() == {"one.txt": " M"}
    assert repo.read("one.txt") == "one\nolder\n"


def test_pop_is_refused_when_it_would_overwrite_changes(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("one.txt", "one\nstashed\n")
    repo("stash", "push", "--message", "stashed")
    repo.write("one.txt", "one\nlocal\n")
    # Two stashes, so that the cursor's row is the only one on its background.
    repo.write("two.txt", "two\n")
    repo("stash", "push", "--include-untracked", "--message", "other")
    repo.write("one.txt", "one\nlocal\n")
    ui = jazygit()

    ui.stash.try_to_pop("stashed")

    ui.app.wait_for("Popping the stash failed")
    assert repo.stashes() == ["other", "stashed"]
    assert repo.read("one.txt") == "one\nlocal\n"


def test_drop_a_stash_leaves_the_others_and_the_working_tree(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("one.txt", "one\nolder\n")
    repo("stash", "push", "--message", "older")
    repo.write("one.txt", "one\nnewer\n")
    repo("stash", "push", "--message", "newer")
    repo.write("one.txt", "one\nuncommitted\n")
    ui = jazygit()

    ui.stash.drop("older")

    assert repo.stashes() == ["newer"]
    assert repo.read("one.txt") == "one\nuncommitted\n"


def test_checkout_brings_the_changes_across_through_a_stash(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "1\n2\n3\n4\n5\n", "two.txt": "two\n"})
    repo("branch", "feature")
    repo.commit("Change one on main", **{"one.txt": "main\n2\n3\n4\n5\n"})
    # Staged and unstaged; the staged change to a file the checkout would overwrite, far enough from what main
    # changed in it to apply on feature.
    repo.write("one.txt", "main\n2\n3\n4\nstaged\n")
    repo("add", "one.txt")
    repo.write("two.txt", "two\nunstaged\n")
    ui = jazygit()

    ui.branches.checkout_bringing_changes("feature")

    assert repo.current_branch() == "feature"
    assert repo.read("one.txt") == "1\n2\n3\n4\nstaged\n"
    assert repo.status() == {"one.txt": "M ", "two.txt": " M"}
    assert repo.stashes() == []


def test_a_pop_that_conflicts_keeps_the_stash_and_leaves_the_conflicts_to_resolve(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("one.txt", "stashed\n")
    repo("stash", "push", "--message", "work")
    repo.commit("Change one", **{"one.txt": "committed\n"})
    ui = jazygit()

    ui.stash.try_to_pop("work")

    ui.app.wait_for("Popping the stash failed: CONFLICT")
    ui.app.press("enter")
    ui.app.wait_gone("╭Error")
    ui.caught_up()
    assert repo.stashes() == ["work"]
    assert repo.conflicts() == ["one.txt"]
    assert "CONFLICTS (1)" in ui.app.pane_text("Repo")
    # The stash kept has the focus, and the files pane lists its files: the branch checked out lists those of the
    # working tree (ADR 141).
    ui.branches.select("main")
    ui.app.wait_in("Files", "UU one.txt")
    assert repo.subjects() == ["Change one", "Add one"]


def test_stash_with_nothing_to_stash_is_refused(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    ui = jazygit()

    ui.files.focus()
    ui.app.press("s")

    ui.app.wait_for("No changes to stash")
    assert repo.stashes() == []


def test_stash_only_untracked_files(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo.write("new.txt", "brand new\n")
    ui = jazygit()

    ui.files.stash("untracked")

    assert repo.stashes() == ["untracked"]
    assert repo.status() == {}
    assert repo.read("new.txt") is None

    ui.stash.pop("untracked")

    assert repo.stashes() == []
    assert repo.status() == {"new.txt": "??"}
    assert repo.read("new.txt") == "brand new\n"


def test_stash_before_the_first_commit_is_refused(repo, jazygit):
    repo.write("new.txt", "brand new\n")
    ui = jazygit()

    ui.files.focus()
    ui.app.press("s")
    ui.app.wait_for("Stash unstaged changes")
    ui.app.press("a")
    ui.confirm("name (optional)")

    ui.app.wait_for("Stash failed: You do not have the initial commit yet")
    assert repo.stashes() == []
    assert repo.status() == {"new.txt": "??"}
