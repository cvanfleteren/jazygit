package net.vanfleteren.jazygit.features.branches.tag;

import net.vanfleteren.jazygit.features.branches.panes.branches.BranchesPane;
import net.vanfleteren.jazygit.features.branches.tag.content.TagSource;
import net.vanfleteren.jazygit.features.branches.tag.content.TagsShown;
import net.vanfleteren.jazygit.features.branches.tag.create.CreateTagAction;
import net.vanfleteren.jazygit.features.branches.tag.delete.DeleteTagAction;
import net.vanfleteren.jazygit.features.branches.tag.push.PushTagAction;
import net.vanfleteren.jazygit.kernel.ui.Feature;
import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * The tags, in a tab of the branches pane after the worktrees (ADR 216): listed newest first, created at HEAD or at a
 * commit, deleted here or on the remote, and pushed. The keys on a tag are bound in {@link Scopes#TAGS} by the
 * features they belong to: checking it out by the checkout, copying its commit's sha by the copy. Adding an operation
 * is adding its subpackage, and listing its action here.
 */
public final class TagFeature {

    /**
     * Its tab, which hosts the keys that switch the tabs of the pane; what it reads, while it is shown; what the
     * content panel shows of the highlighted tag; and the operations, in the order their keys are listed.
     */
    public static final Feature FEATURE = Feature.of(
                    FeatureAction.ofKeys(keys -> keys.host(Scopes.TAGS, Scopes.PANE_TABS)),
                    CreateTagAction.ACTION,
                    DeleteTagAction.ACTION,
                    PushTagAction.ACTION)
            .filling(BranchesPane.TABS, TagsShown::tab)
            .reacting(TagsUpdate::reacting)
            .showing(new TagSource())
            .explaining(TagsShown.ANNOTATED_LEGEND, TagsShown.LIGHTWEIGHT_LEGEND);

    private TagFeature() {}
}
