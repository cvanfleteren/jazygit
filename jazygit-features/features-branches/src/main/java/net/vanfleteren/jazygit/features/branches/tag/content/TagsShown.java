package net.vanfleteren.jazygit.features.branches.tag.content;

import io.vavr.control.Option;
import java.time.Duration;
import java.time.Instant;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.features.branches.tag.TagsMsg;
import net.vanfleteren.jazygit.features.branches.tag.TagsView;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.ui.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.keys.Legend;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import net.vanfleteren.jazygit.kernel.ui.tabs.PaneTab;
import net.vanfleteren.jazygit.kernel.ui.text.TimeText;
import net.vanfleteren.jazygit.kernel.ui.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.widgets.LoadableList;
import net.vanfleteren.jazygit.kernel.ui.widgets.LoadableList.Seg;

/**
 * The tags as the branches pane shows them in a tab (ADR 216): a row a tag, newest first, marked as annotated or
 * lightweight, with its name, how long ago it was made, its subject made short and the short sha of its commit; and
 * what the highlighted one is in the content panel ({@link TagSource}).
 */
public final class TagsShown {

    /**
     * What marks an annotated tag, which has a message, a tagger and a date of its own.
     */
    static final String ANNOTATED = "●";

    /**
     * What marks a lightweight tag, a name for a commit only.
     */
    static final String LIGHTWEIGHT = "○";

    /**
     * What the mark of an annotated tag means, under the keys of the tags.
     */
    public static final Legend ANNOTATED_LEGEND =
            new Legend(Scopes.TAGS.id(), ANNOTATED, "branches.help.tags.legend.annotated");

    /**
     * What the mark of a lightweight tag means, under the keys of the tags.
     */
    public static final Legend LIGHTWEIGHT_LEGEND =
            new Legend(Scopes.TAGS.id(), LIGHTWEIGHT, "branches.help.tags.legend.lightweight");

    // Wide enough for the longest age, as "365d", and a space.
    private static final int AGE_WIDTH = 5;

    private TagsShown() {}

    /**
     * The tab of the tags, which the branches pane always has.
     */
    public static Option<PaneTab<?>> tab(Model model) {
        TagsView view = model.part(TagsView.PART);
        return Option.of(new PaneTab<>(
                TagsView.TAB,
                Messages.get("branches.tags.title"),
                Scopes.TAGS,
                view.tags(),
                entry -> LoadableList.Item.later(1, () -> row(entry, model.now())),
                Option.of(Messages.get("branches.tags.empty")),
                entry -> selected(view, entry),
                TagEntry::tag));
    }

    /**
     * The row of {@code entry}: its mark, its name, its age at {@code now}, its subject made short, which is cut first
     * where the pane is narrow, and the short sha of its commit.
     */
    static LoadableList.Row row(TagEntry entry, Instant now) {
        return LoadableList.Row.of(
                Seg.styled((entry.annotated() ? ANNOTATED : LIGHTWEIGHT) + " ", Theme.Classes.DIM),
                Seg.styled(entry.name() + " ", Theme.Classes.BOLD),
                Seg.styled(pad(TimeText.age(Duration.between(entry.date(), now)), AGE_WIDTH), Theme.Classes.DIM),
                Seg.of(entry.subject() + " ").shrinking(),
                Seg.styled(entry.commit().shortSha(), Theme.Classes.SHA));
    }

    /**
     * What highlighting {@code entry} asks for: that the tags know it is highlighted, unless they do.
     */
    static Option<Msg> selected(TagsView view, Option<TagEntry> entry) {
        return entry.filter(highlighted -> !view.highlighted().contains(highlighted.tag()))
                .map(highlighted -> new TagsMsg.Highlighted(highlighted.tag()));
    }

    /**
     * {@code text} and the spaces after it that make it {@code width} wide, and one space at least.
     */
    private static String pad(String text, int width) {
        return text + " ".repeat(Math.max(1, width - text.length()));
    }
}
