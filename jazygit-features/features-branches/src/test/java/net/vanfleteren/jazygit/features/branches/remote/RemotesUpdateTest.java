package net.vanfleteren.jazygit.features.branches.remote;

import static net.vanfleteren.jazygit.kernel.state.TestModels.loaded;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.features.branches.branch.tabs.BranchesTabUpdate;
import net.vanfleteren.jazygit.features.branches.remote.edit.AddRemoteCmd;
import net.vanfleteren.jazygit.features.branches.remote.edit.EditRemoteCmd;
import net.vanfleteren.jazygit.features.branches.remote.fetch.FetchRemoteCmd;
import net.vanfleteren.jazygit.features.branches.remote.remove.RemoveRemoteCmd;
import net.vanfleteren.jazygit.kernel.state.KernelEvent;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.PaneId;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.view.BranchesTab;
import net.vanfleteren.jazygit.kernel.state.view.NoLog;
import org.junit.jupiter.api.Test;

/**
 * Which remote the remotes tab has open: Enter opens one, Escape closes it, and an operation on it follows what it did
 * (ADR 218).
 */
class RemotesUpdateTest {

    private static final RemoteName ORIGIN = new RemoteName("origin");
    private static final RemoteName UPSTREAM = new RemoteName("upstream");

    private static Option<RemoteName> open(Model model) {
        return model.repoView().branches().remote();
    }

    private static Model opened(RemoteName remote) {
        return Update.update(loaded(), new RemotesMsg.Opened(remote)).model();
    }

    @Test
    void enterOpensARemoteAndEscapeGoesBackToTheRemotes() {
        Model origin = opened(ORIGIN);

        assertEquals(Option.of(ORIGIN), open(origin));
        assertEquals(
                Option.none(),
                open(Update.update(origin, new RemotesMsg.Closed()).model()));
    }

    @Test
    void openingOrClosingARemoteForgetsTheRemoteHighlightedAsHavingNoLog() {
        // A remote without branches lists nothing that would say what to show instead.
        Model highlighted = loaded().mapRepoView(repoView ->
                repoView.mapBranches(branches -> branches.withNoLog(Option.of(new NoLog.Remote(ORIGIN)))));

        Model origin = Update.update(highlighted, new RemotesMsg.Opened(ORIGIN)).model();
        Model back = Update.update(
                        origin.mapRepoView(repoView -> repoView.mapBranches(
                                branches -> branches.withNoLog(Option.of(new NoLog.Remote(ORIGIN))))),
                        new RemotesMsg.Closed())
                .model();

        assertEquals(Option.none(), origin.repoView().branches().noLog());
        assertEquals(Option.none(), back.repoView().branches().noLog());
    }

    @Test
    void showingAnotherTabClosesTheRemote() {
        Model shown = BranchesTabUpdate.reacting(
                        opened(ORIGIN), new KernelEvent.TabShown(PaneId.BRANCHES, BranchesTab.LOCAL.id()))
                .model();

        assertEquals(Option.none(), open(shown));
    }

    @Test
    void theRemoteOpenFollowsItsRename() {
        Model renamed = Update.update(
                        opened(ORIGIN),
                        new RemotesMsg.Changed(new EditRemoteCmd(ORIGIN, UPSTREAM, Option.none()), List.empty()))
                .model();

        assertEquals(Option.of(UPSTREAM), open(renamed));
    }

    @Test
    void theRemoteOpenClosesOnceRemovedAndStaysWhenAnotherIs() {
        Model removed = Update.update(
                        opened(ORIGIN), new RemotesMsg.Changed(new RemoveRemoteCmd(ORIGIN, true), List.empty()))
                .model();
        Model other = Update.update(
                        opened(ORIGIN), new RemotesMsg.Changed(new RemoveRemoteCmd(UPSTREAM, true), List.empty()))
                .model();

        assertEquals(Option.none(), open(removed));
        assertEquals(Option.of(ORIGIN), open(other));
    }

    @Test
    void changingARemoteChangesWhatTheForgesReadButFetchingItDoesNot() {
        assertTrue(new AddRemoteCmd(ORIGIN, new RemoteUrl("https://example.com/a.git")).changesForge());
        assertTrue(new RemoveRemoteCmd(ORIGIN, true).changesForge());
        assertFalse(new FetchRemoteCmd(ORIGIN).changesForge());
    }
}
