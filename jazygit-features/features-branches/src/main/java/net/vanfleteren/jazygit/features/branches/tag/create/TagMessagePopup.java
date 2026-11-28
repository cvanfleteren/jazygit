package net.vanfleteren.jazygit.features.branches.tag.create;

import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.popup.TextPopup;

/**
 * Asking for the message of the new tag {@code tag} at {@code at}: with one it is annotated, without one lightweight.
 *
 * @param message the message as far as it was typed
 */
public record TagMessagePopup(Revision at, Tag tag, String message) implements TextPopup {

    public TagMessagePopup(Revision at, Tag tag) {
        this(at, tag, "");
    }

    @Override
    public String text() {
        return message;
    }

    @Override
    public TagMessagePopup withText(String text) {
        return new TagMessagePopup(at, tag, text);
    }
}
