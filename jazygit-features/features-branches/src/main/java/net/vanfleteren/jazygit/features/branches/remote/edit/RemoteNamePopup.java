package net.vanfleteren.jazygit.features.branches.remote.edit;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.popup.TextPopup;

/**
 * Asking for the name of a remote: a new one, or {@code editing}, which it renames.
 *
 * @param name the name as far as it was typed
 */
public record RemoteNamePopup(Option<RemoteName> editing, String name) implements TextPopup {

    @Override
    public String text() {
        return name;
    }

    @Override
    public RemoteNamePopup withText(String text) {
        return new RemoteNamePopup(editing, text);
    }
}
