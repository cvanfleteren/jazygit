package net.vanfleteren.jazygit;

import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;

/**
 * The rules every module of the application keeps, from lib-lens up to jazygit-app (ADR 136). Each takes them in
 * with {@code ArchTests.in(AppRules.class)} and runs them on its own classes; a rule about classes a module does not
 * have finds nothing there. That a module does not use one above it the compiler sees to. The rules name the types of
 * the state and of the core as text, as this module is below them.
 *
 * <p>The rules are split across four focused classes, each of which can be run on its own:
 *
 * <ul>
 *   <li>{@link AppPureRules} — updates, messages, popups and the model are pure
 *   <li>{@link AppBoundaryRules} — module boundaries, what sees what
 *   <li>{@link AppImmutabilityRules} — fields are final, values are values all the way down
 *   <li>{@link AppTypesRules} — messages and errors are sealed, bodies are records
 * </ul>
 *
 * This facade gathers them all, so a module that wants every rule needs only one import.
 */
public final class AppRules {

    static final String ROOT = AppPredicates.ROOT;
    static final String MSG = ROOT + ".kernel.state.Msg";
    static final String CMD = ROOT + ".kernel.state.Cmd";
    static final String POPUP = ROOT + ".kernel.state.popup.Popup";
    static final String BODY = ROOT + ".kernel.ui.content.Body";
    static final String APP_ERROR = ROOT + ".kernel.state.AppError";
    static final String PROGRAM = ROOT + ".kernel.state.Program";
    static final String BUG = ROOT + ".kernel.state.Failure$Bug";
    static final String START_APP = ROOT + ".app.StartApp";
    static final String EXECUTED_COMMAND = ROOT + ".core.process.ExecutedCommand";
    static final String GH_BRANCH = ROOT + ".core.gh.model.ForgeBranch";
    static final String MARKDOWN_IMAGE = ROOT + ".kernel.toolkit.markdown.MarkdownImage";
    static final String DECODER = ROOT + ".lib.json.Decoder";
    static final String OPTION = "io.vavr.control.Option";

    // The updates, the messages, the popups and the model, which are pure; nested classes included.
    static final String PURE =
            ".*\\.(\\w*(Update|Msg|Popup)|Model|Preview|Loadable|AppError|Phrase|Operation|LogEntry|CommandLog)(\\$.*)?";
    // The dialogs of the features, which are views; nested classes included.
    static final String DIALOGS = ".*Dialogs?(\\$.*)?";

    /**
     * The packages in which a feature keeps what it shows in the content panel, its source and its body, which are
     * views as its dialogs are (ADR 157): a {@code content} package in a feature, as {@code githubbuilds.content};
     * the panes a group of features draws, in its {@code panes} package, as {@code changes.panes.commits}
     * (ADR 158); and what its dialogs and panes draw with, in its {@code widgets} package, as {@code github.widgets}
     * (ADR 168).
     */
    static final String[] FEATURE_CONTENT = {
        "..jazygit.features.changes..content..",
        "..jazygit.features.branches..content..",
        "..jazygit.features.github..content..",
        "..jazygit.features.githubbuilds..content..",
        "..jazygit.features.chrome..content..",
        "..jazygit.features.midway..content..",
        "..jazygit.features.changes.panes..",
        "..jazygit.features.branches.panes..",
        "..jazygit.features.github.panes..",
        "..jazygit.features.githubbuilds.panes..",
        "..jazygit.features.chrome.panes..",
        "..jazygit.features.changes.widgets..",
        "..jazygit.features.branches.widgets..",
        "..jazygit.features.github.widgets..",
        "..jazygit.features.forge.widgets..",
        "..jazygit.features.chrome.widgets.."
    };

    /**
     * The packages of the features, in their groups.
     */
    static final String[] FEATURES = {
        "..jazygit.features.changes..",
        "..jazygit.features.branches..",
        "..jazygit.features.forge..",
        "..jazygit.features.github..",
        "..jazygit.features.githubbuilds..",
        "..jazygit.features.forgejo..",
        "..jazygit.features.chrome.."
    };

    /**
     * The packages whose classes are values: the state, the features, the settings, the command line and the lens.
     */
    static final String[] VALUES = {
        "..jazygit.kernel.state..",
        "..jazygit.features.changes..",
        "..jazygit.features.branches..",
        "..jazygit.features.forge..",
        "..jazygit.features.github..",
        "..jazygit.features.githubbuilds..",
        "..jazygit.features.forgejo..",
        "..jazygit.features.chrome..",
        "..jazygit.kernel.settings..",
        "..jazygit.app.cli..",
        "..jazygit.lib.lens.."
    };

    /**
     * The packages whose code is pure: the state, the features and the lens.
     */
    static final String[] PURE_PACKAGES = {
        "..jazygit.kernel.state..",
        "..jazygit.features.changes..",
        "..jazygit.features.branches..",
        "..jazygit.features.forge..",
        "..jazygit.features.github..",
        "..jazygit.features.githubbuilds..",
        "..jazygit.features.forgejo..",
        "..jazygit.features.chrome..",
        "..jazygit.lib.lens.."
    };

    /**
     * Rules about purity: updates, messages, popups and the model are pure values that never run git, gh, or show
     * anything.
     */
    @ArchTest
    static final ArchTests pureRules = ArchTests.in(AppPureRules.class);

    /**
     * Rules about module boundaries: which modules can see which other modules.
     */
    @ArchTest
    static final ArchTests boundaryRules = ArchTests.in(AppBoundaryRules.class);

    /**
     * Rules about immutability and value design: fields are final, values are values all the way down.
     */
    @ArchTest
    static final ArchTests immutabilityRules = ArchTests.in(AppImmutabilityRules.class);

    /**
     * Rules about value types: messages and errors are sealed, bodies are records.
     */
    @ArchTest
    static final ArchTests typeRules = ArchTests.in(AppTypesRules.class);

    private AppRules() {}

    /**
     * What a value holds is named: no vavr tuple and no {@code Option<Option<…>>} in a field, a record component, a
     * parameter or a return type, but a record or a sealed type that says what each part is.
     */
    static com.tngtech.archunit.lang.ArchCondition<com.tngtech.archunit.core.domain.JavaClass> holdWhatTheyNameOnly() {
        return AppImmutabilityRules.holdWhatTheyNameOnly();
    }
}
