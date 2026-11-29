"""The remotes tab of the branches pane: the remotes, each opened for its branches, added, edited, removed and
fetched one at a time (ADR 218)."""

from pathlib import Path

from harness import Git


def without_auto_fetch(env):
    """Turns fetching at the start and every minute off in the settings file, so that only the app's keys fetch."""
    config = Path(env["XDG_CONFIG_HOME"]) / "jazygit" / "config.toml"
    with config.open("a") as file:
        file.write("\n[git]\nauto-fetch = false\n")


def bare_with_main(tmp_path, env, name: str) -> Git:
    """A bare repository with one commit on main, to add as a remote."""
    seed = Git(tmp_path / f"{name}-seed", env)
    seed.path.mkdir()
    seed("init", "--initial-branch=main")
    seed.commit(f"Add {name}", **{f"{name}.txt": f"{name}\n"})
    bare = Git(tmp_path / f"{name}.git", env)
    bare.path.mkdir()
    bare("init", "--bare", "--initial-branch=main")
    seed("push", str(bare.path), "main")
    return bare


def test_a_repository_from_git_init_gets_a_remote_named_origin_and_fetched(repo, tmp_path, env, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    remote = bare_with_main(tmp_path, env, "project")
    ui = jazygit()
    ui.app.focus("Branches")
    ui.branches.show_tab("Remotes")
    ui.app.wait_for("No remotes: n adds one")

    ui.app.press("n")
    ui.app.wait_for("New remote")
    # The first remote is named origin at first.
    ui.app.press("enter")
    ui.enter_text("URL of remote origin", str(remote.path))

    ui.app.eventually(lambda: repo.remote_branches() == ["origin/main"], "origin added and fetched")
    assert repo("config", "remote.origin.url") == str(remote.path)
    ui.app.wait_for(str(remote.path))
    ui.branches.open_remote("origin")
    ui.app.wait_for("origin/main")


def test_editing_a_remote_renames_it_and_points_it_elsewhere(repo, tmp_path, env, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    first = bare_with_main(tmp_path, env, "first")
    moved = bare_with_main(tmp_path, env, "moved")
    repo("remote", "add", "origin", str(first.path))
    repo("fetch", "origin")
    repo("branch", "--set-upstream-to=origin/main", "main")
    ui = jazygit()
    ui.branches.select_remote_itself("origin")

    ui.app.press("e")
    ui.enter_text("Edit remote origin", "upstream")
    ui.enter_text("URL of remote upstream", str(moved.path))

    # Renamed, then pointed elsewhere: two commands, so it waits for the second.
    ui.app.eventually(lambda: repo("remote", "-v").split()[:2] == ["upstream", str(moved.path)],
                      "origin renamed and pointed at moved")
    assert repo("config", "remote.upstream.url") == str(moved.path)
    assert repo.remote_branches() == ["upstream/main"]
    assert repo.upstream("main") == "upstream/main"


def test_removing_a_remote_takes_its_branches_along_once_confirmed(repo, tmp_path, env, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    first = bare_with_main(tmp_path, env, "first")
    other = bare_with_main(tmp_path, env, "other")
    repo("remote", "add", "origin", str(first.path))
    repo("remote", "add", "other", str(other.path))
    repo("fetch", "--all")
    ui = jazygit()
    ui.branches.select_remote_itself("other")

    ui.app.press("d")
    ui.app.wait_for("Remove remote other")
    ui.app.wait_for("Its 1 branch goes")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo("remote").split() == ["origin"], "other removed")
    assert repo.remote_branches() == ["origin/main"]


def test_f_on_a_remote_fetches_it_alone(repo, tmp_path, env, jazygit):
    without_auto_fetch(env)
    repo.commit("Add one", **{"one.txt": "one\n"})
    first = bare_with_main(tmp_path, env, "first")
    other = bare_with_main(tmp_path, env, "other")
    repo("remote", "add", "origin", str(first.path))
    repo("remote", "add", "other", str(other.path))
    ui = jazygit()
    ui.branches.select_remote_itself("other")

    ui.app.press("f")

    ui.app.eventually(lambda: "other/main" in repo.remote_branches(), "other fetched")
    assert "origin/main" not in repo.remote_branches()
    ui.branches.open_remote("other")
    ui.app.wait_for("other/main")


def test_d_deletes_what_is_left_of_a_remote_whose_configuration_went(repo, tmp_path, env, jazygit):
    repo.commit("Add one", **{"one.txt": "one\n"})
    first = bare_with_main(tmp_path, env, "first")
    repo("remote", "add", "gone", str(first.path))
    repo("fetch", "gone")
    repo("config", "--remove-section", "remote.gone")
    ui = jazygit()
    ui.branches.select_remote_itself("gone")

    # git knows no such remote: there is nothing to edit.
    ui.app.press("e")
    # Said in the error popup and in the command log; the popup goes with Escape.
    ui.app.wait_for("no name or URL to edit")
    if "(enter/esc) close" in ui.app.text():
        ui.app.press("escape")
    ui.app.eventually(lambda: "(enter/esc) close" not in ui.app.text(), "the error closed")
    ui.app.press("d")
    ui.app.wait_for("No configuration names gone any more")
    ui.app.press("enter")

    ui.app.eventually(lambda: repo.remote_branches() == [], "the branches left of gone deleted")
