package net.vanfleteren.jazygit.features.branches.remote.edit;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.popup.TextPopup;

/**
 * Asking for the URL of the remote {@code name}: a new one, or {@code editing}, which is then named so.
 *
 * @param url the URL as far as it was typed
 */
public record RemoteUrlPopup(Option<RemoteName> editing, RemoteName name, String url) implements TextPopup {

    @Override
    public String text() {
        return url;
    }

    @Override
    public RemoteUrlPopup withText(String text) {
        return new RemoteUrlPopup(editing, name, text);
    }
}
