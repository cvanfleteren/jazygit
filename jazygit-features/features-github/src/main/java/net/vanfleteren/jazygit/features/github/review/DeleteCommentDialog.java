package net.vanfleteren.jazygit.features.github.review;

import io.vavr.collection.Iterator;
import java.time.Duration;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.toolkit.markdown.MarkdownImages;
import net.vanfleteren.jazygit.kernel.toolkit.markdown.MarkdownScroll;
import net.vanfleteren.jazygit.kernel.toolkit.text.TimeText;
import net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog;

/**
 * Asking to confirm deleting a comment of a review thread: who wrote it, when, and its first line, as GitHub
 * cannot bring it back.
 */
public final class DeleteCommentDialog {

    public static final ConfirmDialog.Spec<DeleteCommentPopup> SPEC = new ConfirmDialog.Spec<>(
            "delete-review-comment",
            DeleteCommentPopup.class,
            popup -> Messages.get("github.dialog.deleteComment.title"),
            DeleteCommentDialog::message,
            DeleteCommentMsg.DeleteConfirmed::new);

    private DeleteCommentDialog() {}

    private static String message(DeleteCommentPopup popup) {
        String author = popup.comment().author().isEmpty()
                ? Messages.get("remarks.ghost")
                : popup.comment().author();
        return Messages.get(
                "github.dialog.deleteComment.message",
                author,
                TimeText.ago(Duration.between(popup.comment().at(), popup.now())),
                firstLine(popup.comment().body()));
    }

    /**
     * The first line of {@code body} with text, without its HTML comments and with its images as text that says so,
     * as a collapsed comment shows it.
     */
    private static String firstLine(String body) {
        return Iterator.ofAll(MarkdownImages.asText(MarkdownScroll.withoutHtmlComments(body))
                        .lines()
                        .iterator())
                .map(String::strip)
                .find(line -> !line.isEmpty())
                .getOrElse("");
    }
}
