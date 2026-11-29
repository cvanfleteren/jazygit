package net.vanfleteren.jazygit.features.branches.remote.edit;

import static net.vanfleteren.jazygit.kernel.state.TestModels.loaded;
import static net.vanfleteren.jazygit.kernel.state.TestModels.typed;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.vavr.collection.HashMap;
import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.branches.StubRemotes;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteAddress;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.features.branches.remote.RemoteError;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import org.junit.jupiter.api.Test;

/**
 * Adding a remote and editing one: its name, then its URL, both filled in for the one edited (ADR 218).
 */
class EditRemoteTest {

    private static final RemoteName ORIGIN = new RemoteName("origin");
    private static final RemoteName UPSTREAM = new RemoteName("upstream");
    private static final RemoteUrl URL = new RemoteUrl("https://example.com/me/app.git");
    private static final RemoteUrl THEIRS = new RemoteUrl("https://example.com/them/app.git");

    /**
     * A repository with the remotes {@code origin}, at {@link #URL}, and {@code upstream}, at {@link #THEIRS}.
     */
    private static final Model REMOTES = loaded().mapRepo(repo -> repo.withRemoteSetup(new RemoteSetup(
            Option.of(ORIGIN),
            Option.none(),
            HashMap.empty(),
            HashSet.of(ORIGIN, UPSTREAM),
            HashMap.of(ORIGIN, RemoteAddress.of(URL), UPSTREAM, RemoteAddress.of(THEIRS)))));

    private static final Model NO_REMOTE = loaded().mapRepo(repo -> repo.withRemoteSetup(RemoteSetup.NONE));

    /**
     * {@code model} asked to add a remote, then {@code name} typed in place of what the dialog started with, and
     * confirmed.
     */
    private static Next named(Model model, EditRemoteMsg requested, String name) {
        Model open = Update.update(model, requested).model();
        return Update.update(typed(open, name), new EditRemoteMsg.NameConfirmed());
    }

    private static Next urlTyped(Next named, String url) {
        return Update.update(typed(named.model(), url), new EditRemoteMsg.UrlConfirmed());
    }

    @Test
    void theFirstRemoteIsNamedOriginAtFirst() {
        assertEquals(
                Option.of(new RemoteNamePopup(Option.none(), "origin")),
                Update.update(NO_REMOTE, new EditRemoteMsg.AddRequested())
                        .model()
                        .popup());
        assertEquals(
                Option.of(new RemoteNamePopup(Option.none(), "")),
                Update.update(REMOTES, new EditRemoteMsg.AddRequested()).model().popup());
    }

    @Test
    void aNewRemoteIsAddedWithItsNameAndUrl() {
        Next named = named(NO_REMOTE, new EditRemoteMsg.AddRequested(), " fork ");

        assertEquals(
                Option.of(new RemoteUrlPopup(Option.none(), new RemoteName("fork"), "")),
                named.model().popup());

        Next added = urlTyped(named, "  " + URL.value() + " ");

        assertEquals(List.of(new AddRemoteCmd(new RemoteName("fork"), URL)), added.cmds());
        assertEquals(Option.none(), added.model().popup());
    }

    @Test
    void aBlankNameOrUrlKeepsTheDialogOpenSayingNothing() {
        Next blankName = named(NO_REMOTE, new EditRemoteMsg.AddRequested(), "  ");
        Next blankUrl = urlTyped(named(NO_REMOTE, new EditRemoteMsg.AddRequested(), "fork"), " ");

        assertTrue(blankName.model().popup().get() instanceof RemoteNamePopup);
        assertTrue(blankUrl.model().popup().get() instanceof RemoteUrlPopup);
        assertEquals(Option.none(), blankUrl.model().outcome().error());
        assertEquals(List.empty(), blankUrl.cmds());
    }

    @Test
    void aNameGitWouldTakeForAnOptionOrThatIsTakenSaysWhyAndKeepsWhatWasTyped() {
        Next option = named(REMOTES, new EditRemoteMsg.AddRequested(), "-x");
        Next taken = named(REMOTES, new EditRemoteMsg.AddRequested(), "upstream");

        assertEquals(
                Option.of(new RemoteNamePopup(Option.none(), "-x")),
                option.model().popup());
        assertEquals(
                Option.of(new RemoteError.InvalidName("-x")),
                option.model().outcome().error());
        assertEquals(
                Option.of(new RemoteError.NameTaken("upstream")),
                taken.model().outcome().error());
    }

    @Test
    void anEditedRemoteStartsWithItsNameAndUrl() {
        Model asked =
                Update.update(REMOTES, new EditRemoteMsg.EditRequested(ORIGIN)).model();
        Next named = Update.update(asked, new EditRemoteMsg.NameConfirmed());

        assertEquals(Option.of(new RemoteNamePopup(Option.of(ORIGIN), "origin")), asked.popup());
        assertEquals(
                Option.of(new RemoteUrlPopup(Option.of(ORIGIN), ORIGIN, URL.value())),
                named.model().popup());
    }

    @Test
    void anEditRenamesAndSetsTheUrlOnlyWhereSomethingChanged() {
        Next renamed = urlTyped(named(REMOTES, new EditRemoteMsg.EditRequested(ORIGIN), "mine"), URL.value());
        Next moved = urlTyped(
                named(REMOTES, new EditRemoteMsg.EditRequested(ORIGIN), "origin"), "https://example.com/b.git");
        Next unchanged = urlTyped(named(REMOTES, new EditRemoteMsg.EditRequested(ORIGIN), "origin"), URL.value());

        assertEquals(List.of(new EditRemoteCmd(ORIGIN, new RemoteName("mine"), Option.none())), renamed.cmds());
        assertEquals(
                List.of(new EditRemoteCmd(ORIGIN, ORIGIN, Option.of(new RemoteUrl("https://example.com/b.git")))),
                moved.cmds());
        assertEquals(List.empty(), unchanged.cmds());
        assertEquals(Option.none(), unchanged.model().popup());
    }

    @Test
    void anEditKeepingItsNameIsNoTakenName() {
        Next named = named(REMOTES, new EditRemoteMsg.EditRequested(UPSTREAM), "upstream");

        assertEquals(Option.none(), named.model().outcome().error());
        assertEquals(
                Option.of(new RemoteUrlPopup(Option.of(UPSTREAM), UPSTREAM, THEIRS.value())),
                named.model().popup());
    }

    @Test
    void theCommandsRenameThenSetTheUrlThroughGit() {
        java.util.List<String> ran = new java.util.ArrayList<>();
        StubRemotes remotes = new StubRemotes() {
            @Override
            public Either<GitFailure, List<ExecutedCommand>> add(RemoteName name, RemoteUrl url) {
                ran.add("add " + name.value() + " " + url.value());
                return StubGit.ran("git remote add");
            }

            @Override
            public Either<GitFailure, List<ExecutedCommand>> rename(RemoteName from, RemoteName to) {
                ran.add("rename " + from.value() + " " + to.value());
                return StubGit.ran("git remote rename");
            }

            @Override
            public Either<GitFailure, List<ExecutedCommand>> setUrl(RemoteName name, RemoteUrl url) {
                ran.add("set-url " + name.value() + " " + url.value());
                return StubGit.ran("git remote set-url");
            }
        };
        new AddRemoteCmd(ORIGIN, URL).perform(StubGit.of().withRemotes(remotes));
        new EditRemoteCmd(ORIGIN, UPSTREAM, Option.of(URL)).perform(StubGit.of().withRemotes(remotes));
        new EditRemoteCmd(ORIGIN, ORIGIN, Option.of(URL)).perform(StubGit.of().withRemotes(remotes));

        assertEquals(
                java.util.List.of(
                        "add origin " + URL.value(),
                        "rename origin upstream",
                        "set-url upstream " + URL.value(),
                        "set-url origin " + URL.value()),
                ran);
    }
}
