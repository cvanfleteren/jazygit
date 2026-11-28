"""The tags, in a tab of the branches pane: created lightweight or annotated, pushed, deleted here and on the remote,
and checked out (ADR 216)."""


def open_tags(ui):
    """Focuses the branches pane and shows its Tags tab."""
    ui.caught_up()
    ui.app.focus("Branches")
    ui.branches.show_tab("Tags")


def test_a_tag_without_a_message_is_lightweight_at_head(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    ui = jazygit()
    ui.app.wait_for("Add one")
    open_tags(ui)
    ui.app.wait_in("Branches", "No tags")

    ui.app.press("n")
    ui.enter_text("New tag at HEAD", "v1.0")
    ui.confirm("Message of tag v1.0")

    ui.app.eventually(lambda: repo.tags() == ["v1.0"], "v1.0 created")
    assert repo("cat-file", "-t", "v1.0") == "commit"
    assert repo("rev-parse", "v1.0") == repo("rev-parse", "HEAD")
    ui.app.wait_in("Branches", "v1.0 Add one")
    # The log is read again, and shows the tag before the subject of its commit.
    ui.app.wait_in("Commits", "v1.0 Add one")


def test_a_tag_with_a_message_at_a_commit_of_the_log_is_annotated(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    first = repo("rev-parse", "HEAD")
    repo.commit("Add two", **{"two.txt": "two\n"})
    ui = jazygit()
    ui.app.wait_for("Add two")
    ui.app.focus("Commits")
    ui.app.move_cursor("Commits", "Add one")

    ui.app.press("T")
    ui.enter_text("New tag at", "v0.1")
    ui.enter_text("Message of tag v0.1", "#1 First release")

    ui.app.eventually(lambda: repo.tags() == ["v0.1"], "v0.1 created")
    assert repo("cat-file", "-t", "v0.1") == "tag"
    assert repo("rev-parse", "v0.1^{commit}") == first
    # Kept as typed: a line starting with # is no comment here.
    assert repo("tag", "-l", "--format=%(contents:subject)", "v0.1") == "#1 First release"
    # The commit, still highlighted, names its tag after its sha in the content panel, as git show does.
    ui.app.wait_for(f"commit {first} (tag: v0.1)")


def test_a_tag_is_pushed_then_deleted_on_the_remote_then_here(repo, origin, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("push", "-q", "--set-upstream", "origin", "main")
    repo("tag", "v1")
    ui = jazygit()
    ui.app.wait_for("Add one")
    open_tags(ui)
    ui.app.move_cursor("Branches", "v1")

    ui.app.press("P")
    ui.confirm("Push tag v1")
    ui.app.eventually(lambda: origin.tags() == ["v1"], "v1 pushed to origin")
    assert origin("rev-parse", "v1") == repo("rev-parse", "v1")

    ui.app.press("d")
    ui.confirm("Delete tag v1", key="r")
    ui.app.eventually(lambda: origin.tags() == [], "v1 deleted on origin")
    assert repo.tags() == ["v1"]

    ui.app.press("d")
    ui.confirm("Delete tag v1", key="d")
    ui.app.eventually(lambda: repo.tags() == [], "v1 deleted here")
    ui.app.wait_in("Branches", "No tags")


def test_checking_out_a_tag_detaches_head_at_its_commit(repo, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    repo("tag", "-a", "-m", "First", "v1")
    repo.commit("Add two", **{"two.txt": "two\n"})
    ui = jazygit()
    ui.app.wait_for("Add two")
    open_tags(ui)
    ui.app.move_cursor("Branches", "v1")

    ui.app.press("space")

    ui.app.eventually(lambda: repo.current_branch() == "", "HEAD detached")
    assert repo("rev-parse", "HEAD") == repo("rev-parse", "v1^{commit}")
