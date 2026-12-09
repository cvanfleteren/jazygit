package net.vanfleteren.jazygit.features.branches.tag.content;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.features.branches.tag.TagsUpdate;
import net.vanfleteren.jazygit.features.branches.tag.TagsView;
import net.vanfleteren.jazygit.kernel.state.AreaId;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.diff.ScrolledContent;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.content.ContentArea;
import net.vanfleteren.jazygit.kernel.ui.content.ContentSource;
import net.vanfleteren.jazygit.kernel.ui.content.Mirrored;
import net.vanfleteren.jazygit.kernel.ui.content.Shown;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * The tag highlighted in the tags tab of the branches pane, while that is shown (ADR 216), in place of the log of a
 * branch: what it is, from what was read with the tags, without another read.
 */
public record TagSource() implements ContentSource {

    /**
     * It shows the tag highlighted in the branches pane.
     */
    public static final ContentArea AREA = ContentArea.of(new AreaId("tag"), Scopes.BRANCHES.pane());

    @Override
    public Option<Shown> shown(Model model, Mirrored pane) {
        return Option.when(pane.equals(Mirrored.BRANCHES) && TagsUpdate.shown(model), () -> tag(model));
    }

    @Override
    public List<ContentArea> areas() {
        return List.of(AREA);
    }

    private static Shown tag(Model model) {
        String title = Messages.get("branches.content.tag.title");
        TagsView view = model.part(TagsView.PART);
        return Shown.whenLoaded(
                title,
                view.tags(),
                tags -> view.highlightedEntry()
                        .<Shown>map(entry -> new Shown.Area(
                                AREA,
                                Messages.get("branches.content.tag.titleFor", entry.name()),
                                new Read(entry),
                                new TagBody(entry, model.now())))
                        .getOrElse(() -> Shown.dim(title, Messages.get("branches.content.noTag"))));
    }

    /**
     * A tag, as an area keeps where it is scrolled to for it.
     */
    public record Read(TagEntry entry) implements ScrolledContent.Other {}
}
