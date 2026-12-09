package net.vanfleteren.jazygit.kernel.toolkit.theme;

import dev.tamboui.css.Styleable;
import dev.tamboui.css.engine.StyleEngine;
import dev.tamboui.style.Color;
import dev.tamboui.style.Modifier;
import dev.tamboui.style.Style;
import dev.tamboui.style.StylePropertyResolver;
import io.vavr.Tuple;
import io.vavr.Tuple2;
import io.vavr.Tuple3;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import io.vavr.control.Try;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.vanfleteren.jazygit.kernel.settings.ThemeName;

/**
 * The CSS styling of the UI: the {@link StyleEngine} holding the stylesheets, and the class names
 * the elements use to be matched by them.
 */
public final class Theme {

    private static final String RESOURCE_DIR = "/net/vanfleteren/jazygit/themes/";

    private Theme() {}

    /**
     * The style engine with all themes loaded, the dark one active.
     */
    public static Either<LoadFailed, StyleEngine> createEngine() {
        StyleEngine engine = StyleEngine.create();
        return List.of(ThemeName.values())
                .map(ThemeName::id)
                .foldLeft(
                        Either.<LoadFailed, StyleEngine>right(engine),
                        (loaded, name) ->
                                loaded.flatMap(e -> Try.run(() -> e.loadStylesheet(name, RESOURCE_DIR + name + ".tcss"))
                                        .toEither()
                                        .mapLeft(cause -> new LoadFailed(name, cause))
                                        .map(done -> e)))
                .peek(e -> e.setActiveStylesheet(ThemeName.DARK.id()));
    }

    /**
     * Makes {@code theme} the active theme, if it is not yet; the next render picks it up.
     */
    public static void activate(StyleEngine engine, ThemeName theme) {
        if (!Option.ofOptional(engine.getActiveStylesheet()).contains(theme.id())) {
            engine.setActiveStylesheet(theme.id());
        }
    }

    /**
     * The styles of spans by their CSS class, as {@code engine} resolves them, for text that is not an
     * element of its own.
     */
    public static SpanStyles spanStyles(StyleEngine engine) {
        // Resolving a class goes over every rule of the theme, and a diff has spans of a few classes on each of its
        // lines, drawn on many threads at once: each class is resolved once for each theme, which only changes whole.
        Map<Tuple2<Option<String>, String>, Style> resolved = new ConcurrentHashMap<>();
        Map<Tuple3<Option<String>, String, String>, Style> refined = new ConcurrentHashMap<>();
        // A piece of code in a changed line takes the background of its line and the colour of its token: one style
        // for each pair of them, not one for each piece, which a long diff has hundreds of thousands of.
        Map<Tuple3<Option<String>, String, String>, Style> code = new ConcurrentHashMap<>();
        return new SpanStyles() {
            @Override
            public Style of(String cssClass) {
                return resolved.computeIfAbsent(
                        Tuple.of(Option.ofOptional(engine.getActiveStylesheet()), cssClass),
                        key -> engine.resolve(new Node("Span", Set.of(cssClass)))
                                .toStyle());
            }

            @Override
            public Style refined(String cssClass, String refinement) {
                return refined.computeIfAbsent(
                        Tuple.of(Option.ofOptional(engine.getActiveStylesheet()), cssClass, refinement),
                        key -> engine.resolve(new Node("Span", Set.of(cssClass, refinement)))
                                .toStyle());
            }

            @Override
            public Style code(String lineClass, String codeClass) {
                return code.computeIfAbsent(
                        Tuple.of(Option.ofOptional(engine.getActiveStylesheet()), lineClass, codeClass),
                        key -> SpanStyles.super.code(lineClass, codeClass));
            }

            @Override
            public StylePropertyResolver markdown() {
                return engine.resolve(new Node("MarkdownElement", Set.of()));
            }
        };
    }

    /**
     * How {@code engine} highlights the selected row: as the {@link Classes#SELECTION} rule says in the pane in
     * use, reversed when the theme has none, and as the {@link Classes#INACTIVE_SELECTION} rule says in the
     * others, not at all when the theme has none.
     */
    public static Highlights highlights(StyleEngine engine) {
        return active -> active
                ? Option.of(ownStyle(engine, Classes.SELECTION))
                        .filter(style -> !style.equals(Style.EMPTY))
                        .getOrElse(Highlights.DEFAULT.of(true))
                : ownStyle(engine, Classes.INACTIVE_SELECTION);
    }

    /**
     * How {@code engine} dims what is behind an open popup: plain text, in the colour of {@code *} or the
     * terminal's own, takes the colour of the {@link Classes#BACKDROP} rule.
     */
    public static Backdrop backdrop(StyleEngine engine) {
        return new Backdrop(Option.ofOptional(baseStyle(engine).fg()), ownStyle(engine, Classes.BACKDROP));
    }

    /**
     * How {@code engine} colours plain text on a highlighted row: as the {@link Classes#SELECTED_TEXT} rule says,
     * on rows with the background of the {@link Classes#SELECTION} rule.
     */
    public static SelectedText selectedText(StyleEngine engine) {
        return new SelectedText(
                Option.ofOptional(ownStyle(engine, Classes.SELECTION).bg()),
                Option.ofOptional(baseStyle(engine).fg()),
                Option.ofOptional(ownStyle(engine, Classes.SELECTED_TEXT).fg()));
    }

    private static Style baseStyle(StyleEngine engine) {
        return engine.resolve(new Node("Highlight", Set.of())).toStyle();
    }

    /**
     * What the rules for {@code cssClass} declare themselves, without what every element gets, like the colours
     * of {@code *}: patched over a row, those would hide the colours of its pieces.
     */
    private static Style ownStyle(StyleEngine engine, String cssClass) {
        Style base = baseStyle(engine);
        Style styled = engine.resolve(new Node("Highlight", Set.of(cssClass))).toStyle();
        Style withFg = Option.ofOptional(styled.fg())
                .filter(fg -> !base.fg().equals(java.util.Optional.of(fg)))
                .map(Style.EMPTY::fg)
                .getOrElse(Style.EMPTY);
        Style withBg = Option.ofOptional(styled.bg())
                .filter(bg -> !base.bg().equals(java.util.Optional.of(bg)))
                .map(withFg::bg)
                .getOrElse(withFg);
        return List.ofAll(styled.addModifiers()).removeAll(base.addModifiers()).foldLeft(withBg, Style::addModifier);
    }

    /**
     * How the selected row of a left pane is highlighted, in the pane in use and in the others.
     */
    @FunctionalInterface
    public interface Highlights {

        /**
         * The highlight before a theme is known: reversed in the pane in use, none in the others.
         */
        Highlights DEFAULT = active -> active ? Style.EMPTY.reversed() : Style.EMPTY;

        Style of(boolean active);
    }

    /**
     * How text is styled that is not an element of its own: the style of a span with a CSS class.
     */
    @FunctionalInterface
    public interface SpanStyles {

        /**
         * No styling, e.g. before a theme is known.
         */
        SpanStyles NONE = cssClass -> Style.EMPTY;

        Style of(String cssClass);

        /**
         * The style of a span of {@code cssClass} that has {@code refinement} too: what the rules for
         * {@code refinement} say over what those for {@code cssClass} do, which is all it gets when the theme has no
         * rules for {@code refinement}.
         */
        default Style refined(String cssClass, String refinement) {
            return of(cssClass).patch(of(refinement));
        }

        /**
         * The style of code in a line of {@code lineClass}: its background and attributes, in the colour of
         * {@code codeClass}, or without a colour of its own, so its text takes the terminal's, when that class gives
         * it none.
         */
        default Style code(String lineClass, String codeClass) {
            return combined(of(lineClass), of(codeClass));
        }

        /**
         * {@code line} in the colour of {@code code}, or without a colour of its own when {@code code} has none.
         */
        private static Style combined(Style line, Style code) {
            return Option.ofOptional(code.fg()).map(line::fg).getOrElse(() -> withoutFg(line));
        }

        private static Style withoutFg(Style style) {
            Style background = style.bg().map(Style.EMPTY::bg).orElse(Style.EMPTY);
            return List.ofAll(style.subModifiers())
                    .foldLeft(
                            List.ofAll(style.addModifiers()).foldLeft(background, Style::addModifier),
                            Style::removeModifier);
        }

        /**
         * How Markdown that is drawn as text is styled: as the theme styles {@code MarkdownElement}, the comments of a
         * pull request; not at all, e.g. before a theme is known.
         */
        default StylePropertyResolver markdown() {
            return StylePropertyResolver.empty();
        }
    }

    /**
     * CSS class names referenced from the stylesheets.
     */
    public static final class Classes {
        public static final String FOCUSED = "focused";
        // A box of choices in a popup, which takes the focus itself and is then shown as a field with it (ADR 100).
        public static final String CHOICES = "choices";
        public static final String BOLD = "bold";
        public static final String DIM = "dim";
        public static final String ERROR = "error";
        public static final String NOTICE = "notice";
        public static final String DISABLED = "disabled";
        /** The letter of an option in a dialog that tells what each of its options does (ADR 200). */
        public static final String CHOICE_KEY = "choice-key";
        /** The command an option runs, in such a dialog (ADR 200). */
        public static final String CHOICE_COMMAND = "choice-command";

        public static final String STAGED = "staged";
        public static final String UNSTAGED = "unstaged";
        public static final String SPINNER = "spinner";
        public static final String AHEAD = "ahead";
        public static final String BEHIND = "behind";
        public static final String GONE = "gone";
        public static final String PULL_REQUEST = "pull-request";
        public static final String UNSEEN = "unseen";
        public static final String CHECKS_PASSED = "checks-passed";
        public static final String CHECKS_FAILED = "checks-failed";
        public static final String CHECKS_RUNNING = "checks-running";
        // The filled part of a bar of how far checks are (ADR 89).
        public static final String CHECKS_PROGRESS = "checks-progress";
        public static final String REVIEW_APPROVED = "review-approved";
        public static final String REVIEW_CHANGES = "review-changes";
        public static final String DIFF_HEADER = "diff-header";
        public static final String DIFF_ADDED = "diff-added";
        public static final String DIFF_REMOVED = "diff-removed";
        public static final String DIFF_HUNK = "diff-hunk";
        // The rich view of a diff (ADR 44).
        public static final String DIFF_FILE_HEADER = "diff-file-header";
        public static final String DIFF_LINE_NUMBER = "diff-line-number";
        // The line numbers of an added and of a removed line: what these rules say over what the rule of
        // DIFF_LINE_NUMBER does, so a theme without them numbers changed lines as the others.
        public static final String DIFF_ADDED_LINE_NUMBER = "diff-added-line-number";
        public static final String DIFF_REMOVED_LINE_NUMBER = "diff-removed-line-number";
        public static final String DIFF_THREAD = "diff-thread";
        public static final String DIFF_THREAD_HEADER = "diff-thread-header";
        public static final String DIFF_THREAD_AUTHOR = "diff-thread-author";
        // The cursor of the rich view (ADR 60).
        public static final String DIFF_CURSOR = "diff-cursor";
        // The bar of the age of the commit a line of a version is blamed on, newest first, in as many shades as
        // Blame.SHADES (ADR 147): a theme that colours none of them draws no bar.
        public static final String BLAME_AGE = "blame-age-";
        // The matches of the search of the content panel, and the one gone to, over all else (ADR 126).
        public static final String SEARCH_MATCH = "search-match";
        public static final String SEARCH_CURRENT = "search-current";
        public static final String DIFF_ADDED_LINE = "diff-added-line";
        public static final String DIFF_ADDED_WORD = "diff-added-word";
        public static final String DIFF_REMOVED_LINE = "diff-removed-line";
        public static final String DIFF_REMOVED_WORD = "diff-removed-word";
        // The code of the rich view coloured by its syntax (ADR 53): the colour of each kind of token, and of the
        // code outside a token on a changed line, which takes the plain colour when a theme gives it none.
        public static final String SYNTAX_KEYWORD = "syntax-keyword";
        public static final String SYNTAX_STRING = "syntax-string";
        public static final String SYNTAX_COMMENT = "syntax-comment";
        public static final String SYNTAX_NUMBER = "syntax-number";
        public static final String SYNTAX_ANNOTATION = "syntax-annotation";
        public static final String SYNTAX_PROPERTY = "syntax-property";
        public static final String SYNTAX_TEXT = "syntax-text";
        public static final String CURRENT_BRANCH = "current-branch";
        public static final String SHA = "sha";
        public static final String TAG = "tag";
        public static final String COPIED = "copied";
        // The sha of a commit not pushed to the upstream of its branch yet (#722).
        public static final String UNPUSHED = "unpushed";
        public static final String IN_PROGRESS = "in-progress";
        public static final String REPO_BRANCH = "repo-branch";
        public static final String REPO_LOCATION = "repo-location";
        /**
         * The name of the checked-out branch and of the worktree that is shown: bold and in a colour, which still
         * shows behind an open popup, where bold does not.
         */
        public static final String CURRENT = "current";
        /**
         * The highlighted row of the left pane that is in use.
         */
        public static final String SELECTION = "selection";
        /**
         * The highlighted row of the other left panes, which the built-in themes hide.
         */
        public static final String INACTIVE_SELECTION = "inactive-selection";
        /**
         * The colour of plain text on a highlighted row, when a theme has one.
         */
        public static final String SELECTED_TEXT = "selected-text";
        /**
         * The colour of plain text behind an open popup.
         */
        public static final String BACKDROP = "backdrop";
        /**
         * The column of a text area past the length its lines are to keep to, as the commit description's 72
         * (ADR 193): what the rule declares besides what every span gets, its background or else its attributes.
         */
        public static final String RULER = "ruler";

        private Classes() {}
    }

    /**
     * A stylesheet of a theme could not be read.
     */
    public record LoadFailed(String theme, Throwable cause) {}

    /**
     * How what is behind an open popup is dimmed: every cell gets the terminal's dim attribute and loses bold, which
     * most terminals let win over dim. Plain text gets {@code plain} on top, as terminals do not always dim their
     * default colour, and text in an RGB colour on an RGB background is blended halfway into it, as terminals do
     * not always dim RGB colours either.
     *
     * @param plainFg the colour of plain text, none when it is the terminal's default
     */
    public record Backdrop(Option<Color> plainFg, Style plain) {

        /**
         * The terminal's dim attribute alone, e.g. before a theme is known.
         */
        public static final Backdrop DIM_ONLY = new Backdrop(Option.none(), Style.EMPTY);

        private static final Style DIM = Style.EMPTY.dim().removeModifier(Modifier.BOLD);

        /**
         * {@code style} dimmed.
         */
        public Style dim(Style style) {
            boolean isPlain = Option.ofOptional(style.fg()).equals(plainFg);
            return (isPlain ? style.patch(plain) : faded(style)).patch(DIM);
        }

        private static Style faded(Style style) {
            return Option.ofOptional(style.fg())
                    .filter(Color.Rgb.class::isInstance)
                    .map(Color.Rgb.class::cast)
                    .flatMap(fg -> Option.ofOptional(style.bg())
                            .filter(Color.Rgb.class::isInstance)
                            .map(bg -> style.fg(halfway(fg, (Color.Rgb) bg))))
                    .getOrElse(style);
        }

        private static Color halfway(Color.Rgb from, Color.Rgb to) {
            return Color.rgb((from.r() + to.r()) / 2, (from.g() + to.g()) / 2, (from.b() + to.b()) / 2);
        }
    }

    /**
     * How plain text on a highlighted row is coloured. The highlight itself is laid over every cell of the row, so
     * it only sets the background, and a colour of its own would hide the colours of the pieces of the row; plain
     * text takes {@code fg} on top, the pieces keep theirs.
     *
     * @param rowBg   the background of a highlighted row, none when the theme highlights rows otherwise
     * @param plainFg the colour of plain text, none when it is the terminal's default
     * @param fg      the colour plain text takes on a highlighted row, none to keep it
     */
    public record SelectedText(Option<Color> rowBg, Option<Color> plainFg, Option<Color> fg) {

        /**
         * Plain text keeps its colour, e.g. before a theme is known.
         */
        public static final SelectedText UNCHANGED = new SelectedText(Option.none(), Option.none(), Option.none());

        /**
         * {@code style} as it is on a highlighted row, when it is a cell of one.
         */
        public Style of(Style style) {
            boolean highlighted =
                    rowBg.isDefined() && Option.ofOptional(style.bg()).equals(rowBg);
            boolean isPlain = Option.ofOptional(style.fg()).equals(plainFg);
            return highlighted && isPlain ? fg.map(style::fg).getOrElse(style) : style;
        }
    }

    private record Node(String styleType, Set<String> cssClasses) implements Styleable {

        @Override
        public java.util.Optional<String> cssId() {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<Styleable> cssParent() {
            return java.util.Optional.empty();
        }
    }
}
