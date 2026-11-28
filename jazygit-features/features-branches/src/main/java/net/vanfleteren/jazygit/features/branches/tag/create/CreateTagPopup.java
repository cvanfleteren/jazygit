package net.vanfleteren.jazygit.features.branches.tag.create;

import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.kernel.state.popup.TextPopup;

/**
 * Asking for the name of a new tag at {@code at}.
 *
 * @param name the name as far as it was typed
 */
public record CreateTagPopup(Revision at, String name) implements TextPopup {

    public CreateTagPopup(Revision at) {
        this(at, "");
    }

    @Override
    public String text() {
        return name;
    }

    @Override
    public CreateTagPopup withText(String text) {
        return new CreateTagPopup(at, text);
    }
}
