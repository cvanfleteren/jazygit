package net.vanfleteren.jazygit.features.branches.remote.content;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteAddress;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.content.Body;
import net.vanfleteren.jazygit.kernel.ui.content.DrawContext;
import net.vanfleteren.jazygit.kernel.ui.content.Drawn;

/**
 * What a remote is, as the content panel shows it for the highlighted one (ADR 218): its name, where it is fetched
 * from and pushed to, how many branches it has, and whether it is the base remote or the one pushed to by default.
 *
 * @param configured whether a {@code remote.<name>} section configures it, rather than only its branches naming it
 * @param branches   how many remote-tracking branches it has
 * @param base       whether it is the base remote (ADR 215)
 * @param pushedTo   whether a branch that follows nothing is pushed there
 */
public record RemoteBody(
        RemoteName remote, RemoteAddress address, boolean configured, int branches, boolean base, boolean pushedTo)
        implements Body {

    @Override
    public Drawn draw(DrawContext context) {
        return Drawn.plain(lines(context.styles()));
    }

    List<Line> lines(Theme.SpanStyles styles) {
        List<String> where = List.of(
                        Option.of(address.url()
                                .map(url -> Messages.get("branches.content.remote.url", url.value()))
                                .getOrElse(() -> Messages.get("branches.content.remote.noUrl"))),
                        address.otherPushUrl().map(url -> Messages.get("branches.content.remote.pushUrl", url.value())))
                .flatMap(line -> line);
        List<String> role = List.of(
                        Option.of(
                                !configured
                                        ? Messages.get("branches.content.remote.leftovers", branches)
                                        : branches == 0
                                                ? Messages.get("branches.content.remote.noBranches")
                                                : Messages.get("branches.content.remote.branches", branches)),
                        Option.when(base, () -> Messages.get("branches.content.remote.base")),
                        Option.when(pushedTo, () -> Messages.get("branches.content.remote.pushedTo")))
                .flatMap(line -> line);
        return List.of(Line.from(Span.styled(
                        Messages.get("branches.content.remote.header", remote.value()), styles.of(Theme.Classes.SHA))))
                .appendAll(where.map(line -> Line.from(Span.raw(line))))
                .append(Line.from(Span.raw("")))
                .appendAll(role.map(line -> Line.from(Span.raw(line))));
    }
}
