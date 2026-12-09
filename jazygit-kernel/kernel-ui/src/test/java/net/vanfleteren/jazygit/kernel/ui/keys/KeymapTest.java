package net.vanfleteren.jazygit.kernel.ui.keys;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.kernel.state.FeatureId;
import net.vanfleteren.jazygit.kernel.state.FeatureMsg;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Scope;
import org.junit.jupiter.api.Test;

/**
 * The keymap as the views see it, without the app: {@code ?} asks for help only when the keymap was given a way to,
 * and the standard keymap is empty, as no {@link Keymap.Source} is on the classpath (ADR 136).
 */
class KeymapTest {

    private static final Scope<String> SCOPE = new Scope<>("probe", "panel.probe.title");

    private static final Probe ALWAYS = new Probe("always");

    private static final Keymap.Binding<String> ON_SELECTED =
            Binding.onSelected("x", "probe.x", selected -> new Probe("selected " + selected));

    @Test
    void aKeyThatMovesWorksAsTheOthersAndIsMarkedSo() {
        Keymap keymap = Keymap.empty()
                .add(SCOPE, Binding.always("a", "probe.a", () -> ALWAYS))
                .moving(SCOPE, Binding.always("n", "probe.n", () -> ALWAYS));

        assertEquals(Option.of(ALWAYS), keymap.handle(SCOPE, KeyEvent.ofChar('n'), Option.none()));
        assertEquals(
                List.of(Binding.Kind.ACTION, Binding.Kind.NAVIGATION),
                keymap.bindings(SCOPE.id()).map(Binding::kind));
        assertEquals(List.of(false, true), keymap.bindings(SCOPE.id()).map(Binding::moves));
    }

    @Test
    void aMoveTheWidgetTakesIsListedButMatchesNoKeyAndSendsNothing() {
        Keymap keymap = Keymap.withHelp((id, actions) -> new Help(id, actions))
                .moving(SCOPE, Binding.listedOnly("j/k", "probe.jk"), Binding.listedOnly("↑/↓", "probe.arrows"));

        assertEquals(
                List.of(Binding.Kind.LISTED, Binding.Kind.LISTED),
                keymap.bindings(SCOPE.id()).map(Binding::kind));
        assertEquals(List.of(true, true), keymap.bindings(SCOPE.id()).map(Binding::moves));
        for (char key : new char[] {'j', 'k'}) {
            assertEquals(Option.none(), keymap.handle(SCOPE, KeyEvent.ofChar(key), Option.of("one")));
        }
        assertFalse(keymap.bindings(SCOPE.id()).exists(binding -> binding.matches(KeyEvent.ofChar('j'))));
        assertEquals(
                Option.of(new Help("probe", List.of(Option.none(), Option.none()))),
                keymap.handle(SCOPE, KeyEvent.ofChar('?'), Option.of("one")));
    }

    @Test
    void theHelpKeyDoesNothingInAKeymapWithoutHelp() {
        Keymap keymap = Keymap.empty().add(SCOPE, Binding.always("a", "probe.a", () -> ALWAYS));

        assertEquals(Option.none(), keymap.handle(SCOPE, KeyEvent.ofChar('?'), Option.of("one")));
    }

    @Test
    void theHelpKeySendsWhatTheHelpMakesOfTheScopeAndItsActionsInOrder() {
        Keymap keymap = Keymap.withHelp((id, actions) -> new Help(id, actions))
                .add(SCOPE, Binding.always("a", "probe.a", () -> ALWAYS), ON_SELECTED);

        assertEquals(
                Option.of(new Help("probe", List.of(Option.of(ALWAYS), Option.of(new Probe("selected one"))))),
                keymap.handle(SCOPE, KeyEvent.ofChar('?'), Option.of("one")));
        // A key that does nothing without a selection is still listed, as doing nothing.
        assertEquals(
                Option.of(new Help("probe", List.of(Option.of(ALWAYS), Option.none()))),
                keymap.handle(SCOPE, KeyEvent.ofChar('?'), Option.none()));
    }

    @Test
    void theOtherKeysWorkTheSameWithOrWithoutHelp() {
        Keymap withHelp =
                Keymap.withHelp((id, actions) -> new Help(id, actions)).add(SCOPE, ON_SELECTED);
        Keymap withoutHelp = Keymap.empty().add(SCOPE, ON_SELECTED);

        for (Keymap keymap : List.of(withHelp, withoutHelp)) {
            assertEquals(
                    Option.of(new Probe("selected one")), keymap.handle(SCOPE, KeyEvent.ofChar('x'), Option.of("one")));
            assertEquals(Option.none(), keymap.handle(SCOPE, KeyEvent.ofChar('x'), Option.none()));
        }
    }

    @Test
    void theKeysAFeatureAddsAreItsOwnAndThoseBeforeStayAsTheyAre() {
        Keymap keymap = Keymap.empty()
                .add(SCOPE, ON_SELECTED)
                .owned(
                        new FeatureId("f"),
                        keys -> keys.add(SCOPE, Binding.always("a", "probe.a", () -> ALWAYS))
                                .global(Keymap.Global.Dispatching.ofChar('g', "probe.g", () -> ALWAYS)));

        assertEquals(
                Option.of(new Probe("selected one")), keymap.handle(SCOPE, KeyEvent.ofChar('x'), Option.of("one")));
        assertEquals(
                Option.of(new FeatureMsg.Owned(new FeatureId("f"), ALWAYS)),
                keymap.handle(SCOPE, KeyEvent.ofChar('a'), Option.of("one")));
        assertEquals(
                Option.of(new FeatureMsg.Owned(new FeatureId("f"), ALWAYS)), keymap.handleGlobal(KeyEvent.ofChar('g')));
        assertEquals(
                List.of(Option.none(), Option.of(new FeatureId("f"))),
                keymap.bindings("probe").map(Binding::feature));
    }

    @Test
    void featuresThatAreOnOrOffBindOneKeyAlikeAndItSendsWhatTheFirstOfThemThatIsOnSends() {
        Probe other = new Probe("other");
        Keymap keymap = Keymap.empty()
                .owned(new FeatureId("f"), keys -> keys.add(SCOPE, Binding.always("a", "f.a", () -> ALWAYS)))
                .owned(new FeatureId("g"), keys -> keys.add(SCOPE, Binding.always("a", "g.a", () -> other)));

        assertEquals(
                Option.of(new FeatureMsg.FirstOn(List.of(
                        new FeatureMsg.Owned(new FeatureId("f"), ALWAYS),
                        new FeatureMsg.Owned(new FeatureId("g"), other)))),
                keymap.handle(SCOPE, KeyEvent.ofChar('a'), Option.of("one")));
        assertEquals(List.of("f.a", "g.a"), keymap.bindings("probe").map(Binding::descriptionKey));
    }

    @Test
    void aKeyOfAFeatureIsRefusedWhenTheKernelOrTheSameFeatureBindsIt() {
        Binding<String> a = Binding.always("a", "probe.a", () -> ALWAYS);
        Keymap kernel = Keymap.empty().add(SCOPE, a);
        Keymap feature = Keymap.empty().owned(new FeatureId("f"), keys -> keys.add(SCOPE, a));

        assertThrows(
                IllegalArgumentException.class, () -> kernel.owned(new FeatureId("f"), keys -> keys.add(SCOPE, a)));
        assertThrows(IllegalArgumentException.class, () -> feature.add(SCOPE, a));
        assertThrows(
                IllegalArgumentException.class, () -> feature.owned(new FeatureId("f"), keys -> keys.add(SCOPE, a)));
        assertThrows(
                IllegalArgumentException.class,
                () -> Keymap.empty()
                        .owned(new FeatureId("f"), keys -> keys.add(SCOPE, Binding.always("?", "f.q", () -> ALWAYS))));
    }

    @Test
    void aKeyBoundAlikeThatSendsNothingForOneFeatureSendsWhatTheOtherSends() {
        Keymap keymap = Keymap.empty()
                .owned(new FeatureId("f"), keys -> keys.add(SCOPE, Binding.onSelected("a", "f.a", selected -> ALWAYS)))
                .owned(new FeatureId("g"), keys -> keys.add(SCOPE, Binding.always("a", "g.a", () -> ALWAYS)));

        assertEquals(
                Option.of(new FeatureMsg.Owned(new FeatureId("g"), ALWAYS)),
                keymap.handle(SCOPE, KeyEvent.ofChar('a'), Option.none()));
    }

    private static final Scope<Integer> GUEST = new Scope<>("guest", "panel.guest.title");

    private static final Binding<Integer> ON_SUBJECT =
            Binding.onSelected("I", "guest.i", subject -> new Probe("subject " + subject));

    @Test
    void aHostedScopesKeysActOnWhatTheViewGivesThem() {
        Keymap keymap =
                Keymap.empty().add(SCOPE, ON_SELECTED).host(SCOPE, GUEST).add(GUEST, ON_SUBJECT);

        assertEquals(
                Option.of(new Probe("subject 7")),
                keymap.handle(SCOPE, KeyEvent.ofChar('I'), Option.of("one"), new Keymap.Hosted<>(GUEST, Option.of(7))));
        // Without a subject from the view, the key does nothing.
        assertEquals(Option.none(), keymap.handle(SCOPE, KeyEvent.ofChar('I'), Option.of("one")));
        // The host's own keys stay its own.
        assertEquals(
                Option.of(new Probe("selected one")),
                keymap.handle(SCOPE, KeyEvent.ofChar('x'), Option.of("one"), new Keymap.Hosted<>(GUEST, Option.of(7))));
    }

    @Test
    void theHelpOfAHostListsTheKeysOfItsGuestsAfterItsOwn() {
        Keymap keymap = Keymap.withHelp((id, actions) -> new Help(id, actions))
                .host(SCOPE, GUEST)
                .add(GUEST, ON_SUBJECT)
                .add(SCOPE, ON_SELECTED);

        assertEquals(List.of("x", "I"), keymap.bindings("probe").map(Binding::key));
        assertEquals(
                Option.of(new Help(
                        "probe", List.of(Option.of(new Probe("selected one")), Option.of(new Probe("subject 7"))))),
                keymap.handle(SCOPE, KeyEvent.ofChar('?'), Option.of("one"), new Keymap.Hosted<>(GUEST, Option.of(7))));
    }

    @Test
    void aGuestKeyTheHostHasIsRefusedWhicheverComesFirst() {
        Keymap hostFirst = Keymap.empty().add(SCOPE, ON_SELECTED).host(SCOPE, GUEST);
        Keymap guestFirst = Keymap.empty().add(GUEST, Binding.always("x", "guest.x", () -> ALWAYS));
        Binding<Integer> x = Binding.always("x", "guest.x", () -> ALWAYS);

        assertThrows(IllegalArgumentException.class, () -> hostFirst.add(GUEST, x));
        assertThrows(
                IllegalArgumentException.class,
                () -> guestFirst.add(SCOPE, ON_SELECTED).host(SCOPE, GUEST));
    }

    @Test
    void twoFeaturesAddingOneKeyToAGuestAreRefused() {
        Keymap one = Keymap.empty().host(SCOPE, GUEST).add(GUEST, ON_SUBJECT);

        assertThrows(
                IllegalArgumentException.class, () -> one.add(GUEST, Binding.always("I", "other.i", () -> ALWAYS)));
    }

    @Test
    void aKeyAHostsFeatureAndAGuestsFeatureBindAlikeSendsWhatTheFirstOfThemThatIsOnSends() {
        Probe guest = new Probe("guest");
        Keymap keymap = Keymap.empty()
                .host(SCOPE, GUEST)
                .owned(new FeatureId("f"), keys -> keys.add(SCOPE, Binding.always("a", "f.a", () -> ALWAYS)))
                .owned(new FeatureId("g"), keys -> keys.add(GUEST, Binding.always("a", "g.a", () -> guest)));

        assertEquals(
                Option.of(new FeatureMsg.FirstOn(List.of(
                        new FeatureMsg.Owned(new FeatureId("f"), ALWAYS),
                        new FeatureMsg.Owned(new FeatureId("g"), guest)))),
                keymap.handle(SCOPE, KeyEvent.ofChar('a'), Option.of("one"), new Keymap.Hosted<>(GUEST, Option.of(7))));
    }

    @Test
    void aGlobalKeyFeaturesBindAlikeSendsWhatTheFirstOfThemThatIsOnSends() {
        Probe other = new Probe("other");
        Keymap keymap = Keymap.empty()
                .owned(
                        new FeatureId("f"),
                        keys -> keys.global(Keymap.Global.Dispatching.ofChar('z', "f.z", () -> ALWAYS)))
                .owned(
                        new FeatureId("g"),
                        keys -> keys.global(Keymap.Global.Dispatching.ofChar('z', "g.z", () -> other)));

        assertEquals(
                Option.of(new FeatureMsg.FirstOn(List.of(
                        new FeatureMsg.Owned(new FeatureId("f"), ALWAYS),
                        new FeatureMsg.Owned(new FeatureId("g"), other)))),
                keymap.handleGlobal(KeyEvent.ofChar('z')));
    }

    @Test
    void twoGlobalKeysOfTheKernelThatMatchOnePressSendWhatTheFirstSends() {
        Probe other = new Probe("other");
        Keymap keymap = Keymap.empty()
                .global(Keymap.Global.Dispatching.ofCtrl('p', "probe.p", () -> ALWAYS))
                .global(Keymap.Global.Dispatching.ofCtrl('P', "probe.P", () -> other));

        assertEquals(Option.of(ALWAYS), keymap.handleGlobal(KeyEvent.ofChar('p', KeyModifiers.CTRL)));
    }

    @Test
    void aGlobalKeyOfAFeatureIsRefusedWhenTheKernelOrTheSameFeatureBindsIt() {
        Keymap.Global z = Keymap.Global.Dispatching.ofChar('z', "probe.z", () -> ALWAYS);
        Keymap kernel = Keymap.empty().global(z);
        Keymap feature = Keymap.empty().owned(new FeatureId("f"), keys -> keys.global(z));

        assertThrows(IllegalArgumentException.class, () -> kernel.owned(new FeatureId("f"), keys -> keys.global(z)));
        assertThrows(IllegalArgumentException.class, () -> feature.global(z));
        assertThrows(IllegalArgumentException.class, () -> feature.owned(new FeatureId("f"), keys -> keys.global(z)));
    }

    @Test
    void theStandardKeymapIsEmptyWithoutTheApp() {
        Keymap standard = Keymap.standard();

        assertTrue(standard.globals().isEmpty());
        assertTrue(standard.bindings(Scopes.FILES.id()).isEmpty());
        assertEquals(Option.none(), standard.handle(Scopes.FILES, KeyEvent.ofChar('?'), Option.none()));
    }

    private record Probe(String name) implements Msg {

        @Override
        public Update.Next apply(Model model) {
            return Update.Next.of(model);
        }
    }

    private record Help(String scopeId, List<Option<Msg>> actions) implements Msg {

        @Override
        public Update.Next apply(Model model) {
            return Update.Next.of(model);
        }
    }
}
