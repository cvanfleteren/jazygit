package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.collection.List;
import io.vavr.control.Option;
import lombok.With;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Part;
import net.vanfleteren.jazygit.kernel.state.view.TabId;

/**
 * The tags the branches pane shows in a tab (ADR 216): those read last, newest first, whether a read runs, and which
 * tag is highlighted.
 *
 * @param tags        the tags read
 * @param reading     whether a read runs; there is one at most
 * @param again       whether the tags are to be read again once that read is done, as they changed while it ran
 * @param highlighted the tag highlighted, once one is
 */
@With
public record TagsView(Loadable<List<TagEntry>> tags, boolean reading, boolean again, Option<Tag> highlighted) {

    /**
     * The tab of the branches pane the tags are shown in.
     */
    public static final TabId TAB = new TabId("branches.tags");

    public static final TagsView NONE = new TagsView(Loadable.loading(), false, false, Option.none());

    /**
     * Where the model keeps the tags. They are read again in another worktree, which shares them.
     */
    public static final Part<TagsView> PART = Part.of("branches.tags", NONE);

    /**
     * The tag highlighted, if one is and it is read.
     */
    public Option<TagEntry> highlightedEntry() {
        return highlighted.flatMap(
                tag -> tags.getOrElse(List.empty()).find(entry -> entry.tag().equals(tag)));
    }
}
