package net.vanfleteren.jazygit.features.changes.edit;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.kernel.settings.EditorProgram;
import net.vanfleteren.jazygit.kernel.settings.Lettered;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Phrase;
import net.vanfleteren.jazygit.kernel.state.edit.EditedFile;
import net.vanfleteren.jazygit.kernel.state.popup.Covering;
import net.vanfleteren.jazygit.kernel.state.popup.ListCursor;
import net.vanfleteren.jazygit.kernel.state.popup.Popup;

/**
 * Asking which of the editors the user set to open files opens {@code file} (ADR 145), over the popup that was open,
 * which it goes back to (ADR 206).
 *
 * @param file        the file, of the working tree or elsewhere on disk
 * @param line        the line it opens at, counted from 1
 * @param editors     each editor that opens files with the letter that chooses it, in the order of the settings file
 * @param title       what the menu is titled, when it is not named by the file
 * @param under       the popup it goes back to, if one was open
 * @param underCursor where the user was in the list of that popup
 */
public record EditPopup(
        EditedFile file,
        int line,
        List<Lettered<EditorProgram>> editors,
        Option<Phrase> title,
        Option<Popup> under,
        ListCursor underCursor)
        implements Covering {

    /**
     * Asking which of {@code editors} opens {@code file} at {@code line}, over no popup, titled by the file.
     */
    public EditPopup(EditedFile file, int line, List<Lettered<EditorProgram>> editors) {
        this(file, line, editors, Option.none(), Option.none(), ListCursor.START);
    }

    @Override
    public EditPopup over(Popup popup) {
        return new EditPopup(file, line, editors, title, Option.of(popup), underCursor);
    }

    /**
     * {@code model} back to the popup under this one, where the user was in it; or without a popup when there is none.
     */
    public Model back(Model model) {
        return under.map(popup -> model.openPopup(popup).withListCursor(underCursor))
                .getOrElse(() -> model.withoutPopup(EditPopup.class));
    }
}
