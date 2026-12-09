package net.vanfleteren.jazygit.kernel.ui.keys;

import dev.tamboui.tui.bindings.KeyTrigger;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.vavr.collection.LinkedHashMap;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.control.Option;
import java.util.ServiceLoader;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.vanfleteren.jazygit.kernel.state.FeatureId;
import net.vanfleteren.jazygit.kernel.state.FeatureMsg;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.PaneId;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.lib.base.Require;

/**
 * The single source of truth for keyboard shortcuts: every key is declared once, with its description, and
 * the panels both react to the keys and the help popup lists them from here. A feature declares the keys it
 * adds to a panel ({@link Scope}) in its own package, through its {@code Feature}; {@link #standard()} is the keymap
 * the app makes of those of every feature, and of the keys that work wherever the focus is ({@link Global}).
 */
public final class Keymap {

    /**
     * The key that shows the keys of the panel that has the focus, and closes that help again.
     */
    public static final String HELP_KEY = "?";

    /**
     * How a binding names the Escape key.
     */
    public static final String ESCAPE = "esc";

    /**
     * How a binding names the Enter key.
     */
    public static final String ENTER = "enter";

    private final Map<String, Section> sections;
    private final List<Global> globals;
    private final Option<BiFunction<String, List<Option<Msg>>, Msg>> help;
    private final Map<String, List<Scope<?>>> guests;
    // The feature whose keys are being added, if they are of one (ADR 171).
    private final Option<FeatureId> owning;

    private Keymap(
            Map<String, Section> sections,
            List<Global> globals,
            Option<BiFunction<String, List<Option<Msg>>, Msg>> help,
            Map<String, List<Scope<?>>> guests,
            Option<FeatureId> owning) {
        this.sections = sections;
        this.globals = globals;
        this.help = help;
        this.guests = guests;
        this.owning = owning;
    }

    /**
     * A keymap without keys, for the features to add theirs to, in which {@link #HELP_KEY} does nothing.
     */
    public static Keymap empty() {
        return new Keymap(LinkedHashMap.empty(), List.empty(), Option.none(), LinkedHashMap.empty(), Option.none());
    }

    /**
     * A keymap without keys, in which {@link #HELP_KEY} sends what {@code help} makes of the id of the panel and of
     * what each of its keys would send. The keymap names no feature, the help included (ADR 136).
     */
    public static Keymap withHelp(BiFunction<String, List<Option<Msg>>, Msg> help) {
        return new Keymap(LinkedHashMap.empty(), List.empty(), Option.of(help), LinkedHashMap.empty(), Option.none());
    }

    /**
     * The key {@code event} is, as {@link Binding#key() bindings} name it: the character, {@link #ESCAPE} or
     * {@link #ENTER}, prefixed with {@code ctrl+} and {@code alt+} when those are held. Shift is left out, as it is
     * already in the character. The keypad's Enter is Enter, as it confirms where the bindings of TamboUI are asked.
     */
    static String name(KeyEvent event) {
        return (event.hasCtrl() ? "ctrl+" : "")
                + (event.hasAlt() ? "alt+" : "")
                + (event.code() == KeyCode.ESCAPE
                        ? ESCAPE
                        : event.code() == KeyCode.ENTER || event.code() == KeyCode.KP_ENTER ? ENTER : event.string());
    }

    /**
     * The keys of the app, as declared by its features: the keymap of the {@link Source} on the classpath, which the
     * app gives. Without the app, as in the tests of the views, it is {@link #empty()}.
     */
    public static Keymap standard() {
        return Found.KEYMAP;
    }

    /**
     * This keymap with {@code bindings} added to the keys of {@code scope}.
     */
    @SafeVarargs
    public final <S> Keymap add(Scope<S> scope, Binding<S>... bindings) {
        return adding(scope, List.of(bindings));
    }

    /**
     * This keymap with {@code bindings} added to the keys of {@code scope} as keys that move: to another row, tab,
     * file, match or panel, rather than doing something there. The help lists them apart.
     */
    @SafeVarargs
    public final <S> Keymap moving(Scope<S> scope, Binding<S>... bindings) {
        return adding(scope, List.of(bindings).map(Binding::navigating));
    }

    private <S> Keymap adding(Scope<S> scope, List<Binding<S>> bindings) {
        List<Binding<?>> all = own(scope.id())
                .appendAll(bindings.map(binding -> owning.map(binding::of).getOrElse(binding)));
        Keymap added = new Keymap(sections.put(scope.id(), new Section(scope, all)), globals, help, guests, owning);
        // The scope's own keys, and those of every scope that hosts it, as its keys are theirs as well (ADR 161).
        added.requireOnce(scope.id());
        guests.filterValues(hosted -> hosted.exists(guest -> guest.id().equals(scope.id())))
                .keySet()
                .forEach(added::requireOnce);
        return added;
    }

    /**
     * This keymap with the keys of {@code guest} among those of {@code host} as well, after its own: the keys of a
     * subject, as a failed build, that features of another group add to a view that shows it, without seeing the
     * view's own keys (ADR 161). A key of the guest that the host or another of its guests has is refused.
     */
    public Keymap host(Scope<?> host, Scope<?> guest) {
        Keymap hosting = new Keymap(
                sections,
                globals,
                help,
                guests.put(
                        host.id(), guests.get(host.id()).getOrElse(List.empty()).append(guest)),
                owning);
        hosting.requireOnce(host.id());
        return hosting;
    }

    /**
     * Fails when a key of {@code scopeId}, with its guests, is bound twice: it would only do what it was bound to
     * first, silently; the help key does nothing else. A key is bound by several features that are on or off for a
     * repository, once each, as two forges do (ADR 175): the first of them that is on has it.
     */
    private void requireOnce(String scopeId) {
        Option<String> twice = boundTwice(bindings(scopeId)
                .map(binding -> new Bound(binding.key(), binding.feature()))
                .append(new Bound(HELP_KEY, Option.none())));
        Require.that(twice.isEmpty(), () -> "The key \"" + twice.get() + "\" is bound twice in " + scopeId);
    }

    /**
     * A key of {@code keys}, each with the feature that binds it if one does, that is bound twice: by the kernel or a
     * feature that is always on and another, or twice by one feature. Features that are on or off may bind a key
     * once each (ADR 175).
     */
    private static Option<String> boundTwice(List<Bound> keys) {
        return keys.groupBy(Bound::key)
                .filterValues(bound -> bound.size() > 1
                        && (bound.exists(key -> key.feature().isEmpty())
                                || bound.distinctBy(Bound::feature).size() < bound.size()))
                .keySet()
                .headOption();
    }

    /**
     * This keymap with the keys {@code adding} adds, of the feature {@code feature}, which is on or off for a
     * repository (ADR 171): what they send does something only while it is on, and the help lists them only then.
     */
    public Keymap owned(FeatureId feature, UnaryOperator<Keymap> adding) {
        Keymap added = adding.apply(new Keymap(sections, globals, help, guests, Option.of(feature)));
        return new Keymap(added.sections, added.globals, added.help, added.guests, owning);
    }

    /**
     * This keymap with the key {@code global} added.
     */
    public Keymap global(Global global) {
        List<Global> all =
                globals.append(owning.map(feature -> Global.of(feature, global)).getOrElse(global));
        Option<String> twice = boundTwice(all.map(added -> new Bound(added.label(), added.feature())));
        Require.that(twice.isEmpty(), () -> "The global key \"" + twice.get() + "\" is bound twice");
        return new Keymap(sections, all, help, guests, owning);
    }

    /**
     * What the keys of {@code scope} do in the event {@code event}: help for {@code ?}, if this keymap has help,
     * otherwise the message of the key, if the scope has it. A key let go does nothing. The keys of the scopes it
     * hosts do nothing here, as they act on what {@code hosted} gives them.
     *
     * @param selection what is selected in the panel, if anything
     * @param hosted    what the scopes it hosts act on, each of the scope it is for (ADR 161)
     */
    public <S> Option<Msg> handle(Scope<S> scope, KeyEvent event, Option<S> selection, Hosted<?>... hosted) {
        if (event.isRelease()) {
            return Option.none();
        }
        List<Hosted<?>> subjects = List.of(hosted);
        if (HELP_KEY.equals(name(event))) {
            return help.map(requested -> requested.apply(scope.id(), actions(scope, selection, subjects)));
        }
        // The scope's own keys and those of the scopes it hosts are one set (ADR 161), which features that are on or
        // off may bind alike (ADR 175).
        return firstOn(sent(own(scope.id()).filter(binding -> binding.matches(event)), selection)
                .appendAll(guestsOf(scope.id())
                        .flatMap(guest -> subject(guest, subjects).sent(this, event))));
    }

    /**
     * What {@code matching}, the bindings of one key, send for {@code selection}, leaving out those that send nothing.
     */
    private static <S> List<Msg> sent(List<Binding<?>> matching, Option<S> selection) {
        return matching.flatMap(binding -> {
            @SuppressWarnings("unchecked")
            Binding<S> typed = (Binding<S>) binding;
            return typed.action().apply(selection);
        });
    }

    /**
     * What a key sends of {@code sent}, what each of its bindings sends: what its one binding sends, or, when
     * features that are on or off bind it alike, what the first of them that is on sends (ADR 175).
     */
    private static Option<Msg> firstOn(List<Msg> sent) {
        // Two global keys of the kernel may match one press with labels that differ, as ctrl+p and ctrl+P: the first
        // has it, as before.
        return sent.size() > 1 && sent.forAll(FeatureMsg.Owned.class::isInstance)
                ? Option.of(new FeatureMsg.FirstOn(sent.map(FeatureMsg.Owned.class::cast)))
                : sent.headOption();
    }

    /**
     * What each key of {@code scope} would send for {@code selection}, in the order of {@link #bindings}: none
     * for a key that does nothing then, as a key of a scope it hosts, which acts on what a view gives it.
     */
    public <S> List<Option<Msg>> actions(Scope<S> scope, Option<S> selection) {
        return actions(scope, selection, List.empty());
    }

    private <S> List<Option<Msg>> actions(Scope<S> scope, Option<S> selection, List<Hosted<?>> hosted) {
        return own(scope.id())
                .map(binding -> {
                    @SuppressWarnings("unchecked")
                    Binding<S> typed = (Binding<S>) binding;
                    return typed.action().apply(selection);
                })
                .appendAll(guestsOf(scope.id())
                        .flatMap(guest -> subject(guest, hosted).actions(this)));
    }

    /**
     * The scopes {@code scopeId} hosts, in the order they were hosted.
     */
    private List<Scope<?>> guestsOf(String scopeId) {
        return guests.get(scopeId).getOrElse(List.empty());
    }

    /**
     * What {@code hosted} gives the scope {@code guest} to act on; nothing when it gives it nothing.
     */
    private static Hosted<?> subject(Scope<?> guest, List<Hosted<?>> hosted) {
        return hosted.find(subject -> subject.scope().id().equals(guest.id())).getOrElse(() -> Hosted.nothing(guest));
    }

    /**
     * The message key of the title of the panel {@code scopeId}, if it has keys.
     */
    public Option<String> titleKey(String scopeId) {
        return sections.get(scopeId).map(section -> section.scope().titleKey());
    }

    /**
     * The keys of the panel {@code scopeId}, in the order the features declared them, then those of the scopes it
     * hosts (ADR 161).
     */
    public List<Binding<?>> bindings(String scopeId) {
        return own(scopeId).appendAll(guestsOf(scopeId).flatMap(guest -> own(guest.id())));
    }

    /**
     * The keys of {@code scopeId} itself, without those of the scopes it hosts.
     */
    private List<Binding<?>> own(String scopeId) {
        return sections.get(scopeId).map(Section::bindings).getOrElse(List.of());
    }

    public List<Global> globals() {
        return globals;
    }

    /**
     * The message of the global key {@code event} is, if it is one.
     */
    public Option<Msg> handleGlobal(KeyEvent event) {
        return firstOn(globals.flatMap(global -> global.handle(event)));
    }

    /**
     * A key that works wherever the focus is.
     */
    public sealed interface Global {

        /**
         * How the key is shown to the user.
         */
        String label();

        /**
         * The message key of what the key does.
         */
        String descriptionKey();

        /**
         * The message to send for {@code event}, if it is this key.
         */
        Option<Msg> handle(KeyEvent event);

        /**
         * The message the key sends, as the help runs it.
         */
        Msg action();

        /**
         * {@code global}, of the feature {@code feature}: what it sends does something only while that is on
         * (ADR 171).
         */
        static Global of(FeatureId feature, Global global) {
            return new Dispatching(
                    global.label(),
                    global.descriptionKey(),
                    event -> global.handle(event).isDefined(),
                    () -> new FeatureMsg.Owned(feature, global.action()));
        }

        /**
         * The feature the key is of, when it is on or off for a repository.
         */
        default Option<FeatureId> feature() {
            return action() instanceof FeatureMsg.Owned(FeatureId feature, var msg)
                    ? Option.of(feature)
                    : Option.none();
        }

        /**
         * A key that sends {@code msg}.
         *
         * @param matches whether an event is this key
         */
        record Dispatching(String label, String descriptionKey, Predicate<KeyEvent> matches, Supplier<Msg> msg)
                implements Global {

            @Override
            public Option<Msg> handle(KeyEvent event) {
                return matches.test(event) ? Option.of(action()) : Option.none();
            }

            @Override
            public Msg action() {
                return msg.get();
            }

            /**
             * A key that sends {@code msg} when {@code c} is typed, without Ctrl, Alt, Super, Hyper or Meta.
             */
            public static Dispatching ofChar(char c, String descriptionKey, Supplier<Msg> msg) {
                return new Dispatching(
                        String.valueOf(c),
                        descriptionKey,
                        event -> KeyTrigger.ch(c).matches(event),
                        msg);
            }

            /**
             * A key that sends {@code msg} when Ctrl and {@code c} are pressed, in either case.
             */
            public static Dispatching ofCtrl(char c, String descriptionKey, Supplier<Msg> msg) {
                return new Dispatching(
                        "ctrl+" + c, descriptionKey, event -> event.hasCtrl() && event.isCharIgnoreCase(c), msg);
            }

            /**
             * The Escape key, which sends {@code msg}.
             */
            public static Dispatching ofEscape(String descriptionKey, Supplier<Msg> msg) {
                return new Dispatching("esc", descriptionKey, KeyEvent::isCancel, msg);
            }

            /**
             * A key that is listed in the help, and runs from it, but that no key press matches: the panels take the
             * press themselves.
             */
            public static Dispatching listedOnly(String label, String descriptionKey, Supplier<Msg> msg) {
                return new Dispatching(label, descriptionKey, event -> false, msg);
            }
        }
    }

    /**
     * A panel that has keys of its own.
     *
     * @param id       the id of the panel
     * @param titleKey the message key of the panel's title
     * @param <S>      what is selected in the panel, which its keys act on
     */
    @SuppressWarnings("UnusedTypeParameter")
    public record Scope<S>(String id, String titleKey) {

        /**
         * The id of the pane the panel is, as the model keeps it.
         */
        public PaneId pane() {
            return new PaneId(id);
        }
    }

    /**
     * A key in a panel.
     *
     * @param key            the key as {@link #name} gives it: the character, {@code " "} for space, prefixed
     *                       with {@code ctrl+} and {@code alt+} when those must be held, as in {@code ctrl+x}
     * @param descriptionKey the message key of what the key does
     * @param action         the message to send for the key, given the selection if there is one
     * @param feature        the id of the feature that added it, when it is on or off for a repository: what it sends
     *                       does nothing while it is off, and the help leaves it out (ADR 171)
     * @param kind           whether it does something or moves, which the help lists apart
     * @param <S>            what is selected in the panel
     */
    public record Binding<S>(
            String key,
            String descriptionKey,
            Function<Option<S>, Option<Msg>> action,
            Option<FeatureId> feature,
            Kind kind) {

        /**
         * A key of the kernel, or of a feature that is always on, that does something.
         */
        public Binding(String key, String descriptionKey, Function<Option<S>, Option<Msg>> action) {
            this(key, descriptionKey, action, Option.none(), Kind.ACTION);
        }

        /**
         * This key, of the feature {@code feature}: what it sends does something only while that is on.
         */
        Binding<S> of(FeatureId feature) {
            return new Binding<>(
                    key,
                    descriptionKey,
                    selection -> action.apply(selection).map(msg -> (Msg) new FeatureMsg.Owned(feature, msg)),
                    Option.of(feature),
                    kind);
        }

        /**
         * This key as one that moves: to another row, tab, file, match or panel, rather than doing something there
         * ({@link Keymap#moving}).
         */
        Binding<S> navigating() {
            return kind == Kind.LISTED ? this : new Binding<>(key, descriptionKey, action, feature, Kind.NAVIGATION);
        }

        /**
         * A key that moves, which the pane's widget takes itself: listed in the help, among the keys that move, but
         * matching no key press and sending nothing. {@code label} says the key or keys, as {@code ↑/↓}.
         */
        public static <S> Binding<S> listedOnly(String label, String descriptionKey) {
            return new Binding<>(label, descriptionKey, selection -> Option.none(), Option.none(), Kind.LISTED);
        }

        /**
         * A key that acts on the selection, and does nothing when nothing is selected.
         */
        public static <S> Binding<S> onSelected(String key, String descriptionKey, Function<S, Msg> msg) {
            return new Binding<>(key, descriptionKey, selection -> selection.map(msg));
        }

        /**
         * A key that does the same whatever is selected.
         */
        public static <S> Binding<S> always(String key, String descriptionKey, Supplier<Msg> msg) {
            return new Binding<>(key, descriptionKey, selection -> Option.of(msg.get()));
        }

        /**
         * Whether {@code event} is this key, with the same Ctrl and Alt held. A key let go is none, as with TamboUI's
         * own bindings.
         */
        public boolean matches(KeyEvent event) {
            return kind != Kind.LISTED && !event.isRelease() && key.equals(name(event));
        }

        /**
         * Whether the key moves rather than does something: one of the keymap's, or one the pane's widget takes.
         */
        public boolean moves() {
            return kind != Kind.ACTION;
        }

        /**
         * How the key is shown to the user.
         */
        public String label() {
            return " ".equals(key) ? Messages.get("key.space") : key;
        }

        /**
         * What a key is for, which the help lists apart.
         */
        public enum Kind {
            /**
             * It does something: checks out, commits, opens a dialog.
             */
            ACTION,
            /**
             * It moves: to another row, tab, file, match or panel.
             */
            NAVIGATION,
            /**
             * It moves, and the pane's widget takes it itself: the help lists it, and nothing else does.
             */
            LISTED
        }
    }

    /**
     * What gives the {@link #standard()} keymap: the app, which knows every feature, as a service
     * ({@code META-INF/services}), so that the views ask for the keymap without naming the app (ADR 136).
     */
    public interface Source {

        /**
         * The keymap of the app.
         */
        Keymap keymap();
    }

    private static final class Found {
        // Looked up once, when the standard keymap is first asked for.
        private static final Keymap KEYMAP =
                ServiceLoader.load(Source.class).findFirst().map(Source::keymap).orElseGet(Keymap::empty);
    }

    /**
     * What a view gives the keys of a scope it hosts to act on (ADR 161).
     *
     * @param scope   the scope hosted
     * @param subject what its keys act on, if anything
     */
    public record Hosted<T>(Scope<T> scope, Option<T> subject) {

        private static <T> Hosted<T> nothing(Scope<T> scope) {
            return new Hosted<>(scope, Option.none());
        }

        private List<Msg> sent(Keymap keymap, KeyEvent event) {
            return Keymap.sent(keymap.own(scope.id()).filter(binding -> binding.matches(event)), subject);
        }

        private List<Option<Msg>> actions(Keymap keymap) {
            return keymap.own(scope.id()).map(binding -> {
                @SuppressWarnings("unchecked")
                Binding<T> typed = (Binding<T>) binding;
                return typed.action().apply(subject);
            });
        }
    }

    private record Section(Scope<?> scope, List<Binding<?>> bindings) {}

    /**
     * A key, and the feature that binds it, if one does.
     */
    private record Bound(String key, Option<FeatureId> feature) {}
}
