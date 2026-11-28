package net.vanfleteren.jazygit.features.branches.tag.create;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagError;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Creating a tag at a commit or at HEAD (ADR 216): its name is asked, then its message, which makes it annotated;
 * without one it is lightweight.
 */
public final class CreateTagUpdate {

    private CreateTagUpdate() {}

    public static Next update(Model model, CreateTagMsg msg) {
        return switch (msg) {
            case CreateTagMsg.Requested(Revision at) -> PopupUpdate.ask(model, new CreateTagPopup(at));
            case CreateTagMsg.NameConfirmed() -> nameConfirmed(model);
            case CreateTagMsg.MessageConfirmed() ->
                PopupUpdate.confirm(
                        model,
                        TagMessagePopup.class,
                        popup -> Option.of(new CreateTagCmd(popup.tag(), popup.at(), message(popup.message()))));
        };
    }

    /**
     * Asks for the message once the name is one git takes for a tag. A blank name keeps the dialog open; another one
     * that is no tag's says why, the dialog still open with what was typed.
     */
    private static Next nameConfirmed(Model model) {
        return model.popup(CreateTagPopup.class)
                .filter(popup -> !popup.name().isBlank())
                .map(popup -> Tag.parse(popup.name())
                        .map(tag -> PopupUpdate.ask(
                                model.withoutPopup(CreateTagPopup.class), new TagMessagePopup(popup.at(), tag)))
                        .getOrElse(() -> Next.of(model.fail(new TagError.InvalidName(popup.name())))))
                .getOrElse(() -> Next.of(model));
    }

    /**
     * The message of the tag, without the whitespace around it; none when it is blank, for a lightweight tag.
     */
    static Option<String> message(String typed) {
        String message = typed.strip();
        return Option.when(!message.isEmpty(), message);
    }
}
