package net.vanfleteren.jazygit.features.changes.diff;

import io.vavr.collection.List;
import net.vanfleteren.jazygit.kernel.ui.Feature;
import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * The diffs: the files of a commit or stash, expanding and folding the context, the versions of a file shown, and
 * searching what the content panel shows (ADR 126), going to a line of it (ADR 140), the options of how the diffs are
 * read and drawn, and the filters that hide hunks of them (ADR 144).
 */
public final class DiffFeature {

    /**
     * The shortcut of the diff options, which works wherever the focus is.
     */
    private static final FeatureAction GLOBAL_KEYS = FeatureAction.ofKeys(keys -> keys.global(
            Keymap.Global.Dispatching.ofCtrl('d', "changes.help.global.diffOptions", DiffOptionsMsg.Requested::new)));

    /**
     * The shortcuts of the split and the context, which work in the content panel, where the diff they change is.
     */
    private static final FeatureAction CONTENT_KEYS = FeatureAction.ofKeys(keys -> List.of(
                    Scopes.DIFF, Scopes.REMARKED_DIFF)
            .foldLeft(
                    keys,
                    (keymap, scope) -> keymap.add(
                            scope,
                            Binding.always("|", "changes.help.diff.split", DiffOptionsMsg.SplitToggled::new),
                            Binding.always("}", "changes.help.diff.moreContext", DiffOptionsMsg.ContextWidened::new),
                            Binding.always(
                                    "{", "changes.help.diff.lessContext", DiffOptionsMsg.ContextNarrowed::new))));

    /**
     * What the app knows of it: its keys, its popups, and the settings of the diff filters.
     */
    public static final Feature FEATURE = Feature.of(
                    CommitFilesAction.ACTION,
                    ExpandAction.ACTION,
                    FoldAction.ACTION,
                    VersionAction.ACTION,
                    ContentSearchAction.ACTION,
                    GoToLineAction.ACTION,
                    CONTENT_KEYS,
                    GLOBAL_KEYS,
                    FeatureAction.ofPopups(DiffOptionsDialog::popups),
                    FeatureAction.ofPopups(DiffFiltersDialog::popups))
            .keeping(DiffFilterSettings.ENABLED, DiffFilterSettings.DEFINITIONS);

    private DiffFeature() {}
}
