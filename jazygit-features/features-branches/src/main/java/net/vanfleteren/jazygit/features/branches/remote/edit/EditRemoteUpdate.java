package net.vanfleteren.jazygit.features.branches.remote.edit;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.features.branches.remote.RemoteError;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Adding a remote, or editing one (ADR 218): its name is asked, then its URL, both filled in for one edited. A new
 * remote is named {@code origin} at first when the repository has none. One no configuration names any more has
 * nothing to edit, which is said instead.
 */
public final class EditRemoteUpdate {

    private EditRemoteUpdate() {}

    public static Next update(Model model, EditRemoteMsg msg) {
        return switch (msg) {
            case EditRemoteMsg.AddRequested() ->
                PopupUpdate.ask(model, new RemoteNamePopup(Option.none(), firstName(setup(model))));
            case EditRemoteMsg.EditRequested(RemoteName remote) ->
                setup(model).configured(remote)
                        ? PopupUpdate.ask(model, new RemoteNamePopup(Option.of(remote), remote.value()))
                        : Next.of(model.fail(new RemoteError.NotConfigured(remote)));
            case EditRemoteMsg.NameConfirmed() -> nameConfirmed(model);
            case EditRemoteMsg.UrlConfirmed() -> urlConfirmed(model);
        };
    }

    /**
     * What the name of a new remote starts out as: {@code origin}, as for a clone, when there is no remote yet.
     */
    static String firstName(RemoteSetup setup) {
        return setup.remotes().isEmpty() ? RemoteBranch.DEFAULT_REMOTE.value() : "";
    }

    /**
     * Asks for the URL once the name is one git can take. A blank name keeps the dialog open; another that git would
     * read as an option, has spaces, or names another remote says why, the dialog still open with what was typed.
     */
    private static Next nameConfirmed(Model model) {
        return model.popup(RemoteNamePopup.class)
                .filter(popup -> !popup.name().isBlank())
                .map(popup -> RemoteName.parse(popup.name())
                        .map(name -> taken(model, popup, name)
                                ? Next.of(model.fail(new RemoteError.NameTaken(popup.name())))
                                : PopupUpdate.ask(
                                        model.withoutPopup(RemoteNamePopup.class),
                                        new RemoteUrlPopup(popup.editing(), name, url(model, popup.editing()))))
                        .getOrElse(() -> Next.of(model.fail(new RemoteError.InvalidName(popup.name())))))
                .getOrElse(() -> Next.of(model));
    }

    private static boolean taken(Model model, RemoteNamePopup popup, RemoteName name) {
        return !popup.editing().contains(name) && setup(model).remotes().contains(name);
    }

    /**
     * What the URL starts out as: that of the remote edited, else nothing.
     */
    private static String url(Model model, Option<RemoteName> editing) {
        return editing.flatMap(remote -> setup(model).address(remote).url())
                .map(RemoteUrl::value)
                .getOrElse("");
    }

    /**
     * Adds the remote, or changes what changed of the one edited; a blank URL keeps the dialog open, and an edit that
     * changes nothing closes it.
     */
    private static Next urlConfirmed(Model model) {
        return model.popup(RemoteUrlPopup.class)
                .filter(popup -> !popup.url().isBlank())
                .map(popup -> {
                    RemoteUrl url = new RemoteUrl(popup.url().strip());
                    return popup.editing()
                            .map(remote -> edited(model, popup, remote, url))
                            .getOrElse(() -> PopupUpdate.confirm(
                                    model,
                                    RemoteUrlPopup.class,
                                    open -> Option.of(new AddRemoteCmd(open.name(), url))));
                })
                .getOrElse(() -> Next.of(model));
    }

    private static Next edited(Model model, RemoteUrlPopup popup, RemoteName remote, RemoteUrl url) {
        Option<RemoteUrl> changedUrl =
                Option.when(!setup(model).address(remote).url().contains(url), url);
        return changedUrl.isEmpty() && popup.name().equals(remote)
                ? Next.of(model.withoutPopup(RemoteUrlPopup.class))
                : PopupUpdate.confirm(
                        model,
                        RemoteUrlPopup.class,
                        open -> Option.of(new EditRemoteCmd(remote, open.name(), changedUrl)));
    }

    private static RemoteSetup setup(Model model) {
        return model.repo().remoteSetup();
    }
}
