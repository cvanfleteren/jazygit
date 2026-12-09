package net.vanfleteren.jazygit.features.branches.tag.content;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.vavr.collection.List;
import java.time.Duration;
import java.time.Instant;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.toolkit.text.TimeText;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.content.Body;
import net.vanfleteren.jazygit.kernel.ui.content.DrawContext;
import net.vanfleteren.jazygit.kernel.ui.content.Drawn;

/**
 * What a tag is, as the content panel shows it for the highlighted one (ADR 216): its name, whether it is annotated,
 * by whom and how long ago at {@code now}, the commit it is on, and the message of an annotated one, indented as a
 * commit's.
 */
public record TagBody(TagEntry entry, Instant now) implements Body {

    private static final String MESSAGE_INDENT = "    ";

    @Override
    public Drawn draw(DrawContext context) {
        return Drawn.plain(lines(context.styles()));
    }

    List<Line> lines(Theme.SpanStyles styles) {
        String ago = TimeText.ago(Duration.between(entry.date(), now));
        List<Line> header = List.of(
                Line.from(Span.styled(
                        Messages.get("branches.content.tag.header", entry.name()), styles.of(Theme.Classes.SHA))),
                Line.from(Span.raw(entry.annotation()
                        .map(annotation -> annotation.tagger().isBlank()
                                ? Messages.get("branches.content.tag.annotated", ago)
                                : Messages.get("branches.content.tag.annotatedBy", annotation.tagger(), ago))
                        .getOrElse(() -> Messages.get("branches.content.tag.lightweight")))),
                Line.from(Span.raw(Messages.get(
                        "branches.content.tag.commit", entry.commit().value()))));
        List<String> message = entry.annotation()
                .map(annotation -> List.ofAll(annotation.message().lines()))
                .getOrElse(() -> List.of(entry.subject()));
        return header.append(Line.from(Span.raw("")))
                .appendAll(message.map(
                        line -> line.isBlank() ? Line.from(Span.raw("")) : Line.from(Span.raw(MESSAGE_INDENT + line))));
    }
}
