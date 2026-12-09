package net.vanfleteren.jazygit.features.branches.panes.branches;

import dev.tamboui.text.Line;
import dev.tamboui.toolkit.elements.Panel;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.view.NoLog;
import net.vanfleteren.jazygit.kernel.state.view.ShownTabs;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import net.vanfleteren.jazygit.kernel.ui.widgets.LoadableList;
import net.vanfleteren.jazygit.kernel.ui.widgets.PaneKeys;

/**
 * The remotes, by name, each with the URL it is fetched from below it (ADR 218). Its keys are those of
 * {@link Scopes#REMOTES}: Enter lists the branches of the highlighted one in its place.
 */
class RemotesList implements BranchesTabList {

    private final LoadableList<List<RemoteName>> list;
    private final Keymap keymap = Keymap.standard();

    /**
     * @param id         the id of the pane the remotes are listed in
     * @param dispatch   receives the messages for the user's actions, on the render thread
     * @param highlights how the highlighted remote is shown, also when the pane is not in use
     */
    RemotesList(
            String id, Consumer<Msg> dispatch, Theme.Highlights highlights, Supplier<Keymap.Hosted<ShownTabs>> tabs) {
        list = new LoadableList<>(
                Messages.get("panel.remotes.title"), id, LoadableList.Reselect.following(name -> name), highlights);
        list.highlightSymbol("");
        list.whenEmpty(Messages.get("branches.panes.branches.remotes.empty"));
        list.onKey(event ->
                PaneKeys.sending(keymap.handle(Scopes.REMOTES, event, selectedRemote(), tabs.get()), dispatch));
    }

    /**
     * The remotes {@code model} lists, by name, once the branches they are read with are.
     */
    static Loadable<List<RemoteName>> remotes(Model model) {
        return model.repo()
                .remoteBranches()
                .map(refs -> model.repo().remoteSetup().listed());
    }

    /**
     * A remote on two lines: its name, and below it the URL it is fetched from, dimmed, or that it has none.
     */
    static LoadableList.Row row(RemoteSetup setup, RemoteName remote) {
        String url = setup.address(remote)
                .url()
                .map(RemoteUrl::value)
                .getOrElse(() -> Messages.get("branches.panes.branches.remotes.noUrl"));
        return new LoadableList.Row(List.of(LoadableList.Seg.of(remote.value())))
                .withDetail(List.of(LoadableList.Seg.styled("  " + url, Theme.Classes.DIM)));
    }

    @Override
    public Panel render(Model model, boolean focused, boolean active, Line title) {
        RemoteSetup setup = model.repo().remoteSetup();
        return list.render(
                remotes(model), remotes -> remotes.map(remote -> row(setup, remote)), focused, active, title);
    }

    /**
     * A remote has no log of its own.
     */
    @Override
    public Option<BranchRef> selectedRef() {
        return Option.none();
    }

    /**
     * The highlighted remote, which the content panel shows in place of a log.
     */
    @Override
    public Option<NoLog> noLog() {
        return selectedRemote().map(NoLog.Remote::new);
    }

    /**
     * The highlighted remote, once the remotes are shown.
     */
    Option<RemoteName> selectedRemote() {
        return list.selected(remotes -> remotes);
    }
}
