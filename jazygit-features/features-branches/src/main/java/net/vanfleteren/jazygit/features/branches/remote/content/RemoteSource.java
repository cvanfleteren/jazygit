package net.vanfleteren.jazygit.features.branches.remote.content;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.kernel.state.AreaId;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.diff.ScrolledContent;
import net.vanfleteren.jazygit.kernel.state.view.BranchesTab;
import net.vanfleteren.jazygit.kernel.state.view.NoLog;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.content.ContentArea;
import net.vanfleteren.jazygit.kernel.ui.content.ContentSource;
import net.vanfleteren.jazygit.kernel.ui.content.Mirrored;
import net.vanfleteren.jazygit.kernel.ui.content.Shown;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * The remote highlighted in the remotes tab of the branches pane, before one is opened (ADR 218), in place of the log
 * of a branch: from what was read with the branches, without another read.
 */
public record RemoteSource() implements ContentSource {

    /**
     * It shows the remote highlighted in the branches pane.
     */
    public static final ContentArea AREA = ContentArea.of(new AreaId("remote"), Scopes.BRANCHES.pane());

    @Override
    public Option<Shown> shown(Model model, Mirrored pane) {
        return Option.when(pane.equals(Mirrored.BRANCHES), () -> highlighted(model))
                .flatMap(remote -> remote)
                .map(remote -> remote(model, remote));
    }

    @Override
    public List<ContentArea> areas() {
        return List.of(AREA);
    }

    /**
     * The remote highlighted, while the remotes tab lists the remotes.
     */
    private static Option<RemoteName> highlighted(Model model) {
        return Option.when(
                        model.repoView().branchesTab().contains(BranchesTab.REMOTE)
                                && model.repoView().branches().remote().isEmpty(),
                        () -> model.repoView().branches().noLog())
                .flatMap(noLog -> noLog)
                .flatMap(noLog -> noLog instanceof NoLog.Remote(RemoteName name) ? Option.of(name) : Option.none());
    }

    private static Shown remote(Model model, RemoteName remote) {
        RemoteSetup setup = model.repo().remoteSetup();
        int branches = model.repo()
                .remoteBranches()
                .toOption()
                .map(refs -> refs.count(ref -> ref.branch().remote().equals(remote)))
                .getOrElse(0);
        return new Shown.Area(
                AREA,
                Messages.get("branches.content.remote.title", remote.value()),
                new Read(remote),
                new RemoteBody(
                        remote,
                        setup.address(remote),
                        setup.configured(remote),
                        branches,
                        setup.base().contains(remote),
                        setup.pushRemote().contains(remote)));
    }

    /**
     * A remote, as an area keeps where it is scrolled to for it.
     */
    public record Read(RemoteName remote) implements ScrolledContent.Other {}
}
