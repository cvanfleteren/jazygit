package net.vanfleteren.jazygit.features.branches.tag.content;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.features.branches.tag.TagsMsg;
import net.vanfleteren.jazygit.features.branches.tag.TagsView;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.toolkit.text.TextWidth;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import net.vanfleteren.jazygit.kernel.ui.tabs.PaneTab;
import net.vanfleteren.jazygit.kernel.ui.widgets.LoadableList;
import net.vanfleteren.jazygit.kernel.ui.widgets.LoadableList.Seg;

/**
 * The tags as the branches pane shows them in a tab (ADR 216), as a table, as lazygit has it: a row a tag, newest
 * first, its name in a column as wide as the longest, then its subject, which is cut where the pane is narrow. Whether
 * it is annotated, when it was made and its commit are in the content panel ({@link TagSource}).
 */
public final class TagsShown {

    private TagsShown() {}

    /**
     * The tab of the tags, which the branches pane always has.
     */
    public static Option<PaneTab<?>> tab(Model model) {
        TagsView view = model.part(TagsView.PART);
        int width = nameWidth(view.tags().getOrElse(List.empty()));
        return Option.of(new PaneTab<>(
                TagsView.TAB,
                Messages.get("branches.tags.title"),
                Scopes.TAGS,
                view.tags(),
                entry -> LoadableList.Item.later(1, () -> row(entry, width)),
                Option.of(Messages.get("branches.tags.empty")),
                entry -> selected(view, entry),
                TagEntry::tag));
    }

    /**
     * How wide the column of the names of {@code tags} is: as the longest of them.
     */
    static int nameWidth(List<TagEntry> tags) {
        return tags.map(entry -> TextWidth.of(entry.name())).max().getOrElse(0);
    }

    /**
     * The row of {@code entry}: its name, in a column {@code width} wide and a space, then its subject.
     */
    static LoadableList.Row row(TagEntry entry, int width) {
        String name = entry.name();
        return LoadableList.Row.of(
                Seg.styled(name + " ".repeat(Math.max(0, width - TextWidth.of(name)) + 1), Theme.Classes.TAG),
                Seg.of(entry.subject()).shrinking());
    }

    /**
     * What highlighting {@code entry} asks for: that the tags know it is highlighted, unless they do.
     */
    static Option<Msg> selected(TagsView view, Option<TagEntry> entry) {
        return entry.filter(highlighted -> !view.highlighted().contains(highlighted.tag()))
                .map(highlighted -> new TagsMsg.Highlighted(highlighted.tag()));
    }
}
