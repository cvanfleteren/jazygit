package net.vanfleteren.jazygit.features.branches.remote.content;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.HashMap;
import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.SampleData;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.RemoteAddress;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteRef;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.view.BranchesTab;
import net.vanfleteren.jazygit.kernel.state.view.NoLog;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.content.Mirrored;
import net.vanfleteren.jazygit.kernel.ui.content.Shown;
import org.junit.jupiter.api.Test;

/**
 * What the content panel shows of the remote highlighted in the remotes tab (ADR 218).
 */
class RemoteSourceTest {

    private static final RemoteName ORIGIN = new RemoteName("origin");
    private static final RemoteName FORK = new RemoteName("fork");
    private static final RemoteAddress ORIGIN_AT = new RemoteAddress(
            Option.of(new RemoteUrl("https://example.com/them/app.git")),
            Option.of(new RemoteUrl("https://example.com/me/app.git")));

    private static final Model REMOTES = TestModels.loaded(SampleData.git())
            .mapRepo(repo -> repo.withRemoteSetup(new RemoteSetup(
                            Option.of(ORIGIN),
                            Option.of(FORK),
                            HashMap.empty(),
                            HashSet.of(ORIGIN, FORK),
                            HashMap.of(ORIGIN, ORIGIN_AT)))
                    .withRemoteBranches(new Loadable.Loaded<>(
                            List.of(ref(ORIGIN, "main"), ref(ORIGIN, "feature"), ref(FORK, "main")))))
            .mapRepoView(repoView -> repoView.withBranchesTab(BranchesTab.REMOTE));

    private static RemoteRef ref(RemoteName remote, String branch) {
        return new RemoteRef(new RemoteBranch(remote, new BranchName(branch)), new Sha("1"), Instant.EPOCH);
    }

    private static Model highlighted(Model model, RemoteName remote) {
        return model.mapRepoView(
                repoView -> repoView.mapBranches(branches -> branches.withNoLog(Option.of(new NoLog.Remote(remote)))));
    }

    private static List<String> lines(Model model) {
        Shown shown = new RemoteSource().shown(model, Mirrored.BRANCHES).get();
        return ((RemoteBody) ((Shown.Area) shown).body())
                .lines(Theme.SpanStyles.NONE)
                .map(line -> line.spans().stream().map(span -> span.content()).reduce("", String::concat));
    }

    @Test
    void theHighlightedRemoteShowsWhereItIsAndWhatItIs() {
        assertEquals(
                List.of(
                        "remote origin",
                        "URL: https://example.com/them/app.git",
                        "Push URL: https://example.com/me/app.git",
                        "",
                        "2 branches: Enter lists them, f fetches it.",
                        "The base remote: branches are compared with their base on it."),
                lines(highlighted(REMOTES, ORIGIN)));
        assertEquals(
                List.of(
                        "remote fork",
                        // Only its branches name it: there is nothing to fetch it from.
                        "No URL configured",
                        "",
                        "1 branch left, of a remote no configuration names any more: d deletes them.",
                        "A branch that follows nothing is pushed here."),
                lines(highlighted(REMOTES, FORK)));
    }

    @Test
    void nothingIsShownOnceARemoteIsOpenOrAnotherTabIsShown() {
        Model open = highlighted(REMOTES, ORIGIN)
                .mapRepoView(repoView -> repoView.mapBranches(branches -> branches.withRemote(Option.of(ORIGIN))));
        Model local = highlighted(REMOTES, ORIGIN).mapRepoView(repoView -> repoView.withBranchesTab(BranchesTab.LOCAL));

        assertEquals(Option.none(), new RemoteSource().shown(open, Mirrored.BRANCHES));
        assertEquals(Option.none(), new RemoteSource().shown(local, Mirrored.BRANCHES));
    }
}
