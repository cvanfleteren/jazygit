package net.vanfleteren.jazygit.app.keys;

import static org.junit.jupiter.api.Assertions.*;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.vavr.Tuple;
import io.vavr.Tuple2;
import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.collection.Set;
import io.vavr.control.Option;
import io.vavr.control.Try;
import java.lang.reflect.Field;
import net.vanfleteren.jazygit.kernel.state.FeatureId;
import net.vanfleteren.jazygit.kernel.state.preferences.Screen;
import net.vanfleteren.jazygit.kernel.ui.Feature;
import org.junit.jupiter.api.Test;

/**
 * Each feature package declares its {@link Feature} once, and {@link Features} lists it (ADR 127): among the features
 * it runs without {@code --without}, as {@link Features#ALL} leaves the forges out in this module's tests (ADR 173,
 * 174). The feature packages are those of the groups of features (ADR 136): each package right under
 * {@code changes}, {@code branches}, {@code chrome} and {@code midway} (ADR 198), and {@code github},
 * {@code githubbuilds} (ADR 224), {@code forgejo} (ADR 174) and {@code agent} (ADR 161) as a whole.
 */
class FeaturesTest {

    private static final String ROOT = "net.vanfleteren.jazygit.features.";

    /**
     * The groups whose packages are features each.
     */
    private static final List<String> GROUPS = List.of("changes", "branches", "chrome", "midway");

    /**
     * The groups that are one feature each.
     */
    private static final List<String> WHOLE = List.of("github", "githubbuilds", "forgejo", "agent");

    /**
     * The top-level feature packages that are no feature: {@code layout} has only global keys, and {@code start} has
     * the popups of the start screen. Each {@code panes} is the feature that brings the panes of its group (ADR 211).
     */
    private static final Set<String> NO_FEATURE = HashSet.of("chrome.layout", "branches.start");

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages(GROUPS.appendAll(WHOLE).map(ROOT::concat).toJavaList());

    /**
     * Each declared feature, with the feature package it is declared in.
     */
    private static List<Tuple2<String, Feature>> declared() {
        return List.ofAll(CLASSES)
                .flatMap(type -> List.ofAll(type.getFields()))
                .filter(field -> field.getRawType().isEquivalentTo(Feature.class)
                        && field.getModifiers().contains(JavaModifier.STATIC))
                .map(field -> Tuple.of(featurePackage(field.getOwner().getPackageName()), value(field)));
    }

    /**
     * The feature package {@code packageName} is in, as {@code changes.stage} or {@code github}; none for the root of a
     * group of features.
     */
    private static String featurePackage(String packageName) {
        String[] parts = packageName.substring(ROOT.length()).split("\\.");
        return WHOLE.contains(parts[0]) || parts.length < 2 ? parts[0] : parts[0] + "." + parts[1];
    }

    private static Feature value(JavaField field) {
        return Try.of(() -> {
                    Field reflected = field.reflect();
                    reflected.setAccessible(true);
                    return (Feature) reflected.get(null);
                })
                .get();
    }

    @Test
    void eachFeaturePackageDeclaresOneFeature() {
        List<String> packages = declared().map(Tuple2::_1);
        assertEquals(packages.distinct(), packages, "a package declares more than one feature");
    }

    @Test
    void everyFeatureIsListedOnce() {
        List<Feature> features = declared().map(Tuple2::_2);
        // Every feature declared, as the app's tests run without GitHub (ADR 173).
        List<Feature> listed = Features.running(Option.none());
        assertTrue(features.forAll(feature -> listed.count(
                        each -> each == feature || each.applying().isDefined() && each.actions() == feature.actions())
                == 1));
        assertEquals(features.size(), listed.size());
    }

    @Test
    void onlyThePackagesThatAreNoFeatureDeclareNone() {
        Set<String> all = HashSet.ofAll(CLASSES)
                .map(JavaClass::getPackageName)
                .map(FeaturesTest::featurePackage)
                .filter(name -> name.contains(".") || WHOLE.contains(name));
        Set<String> withFeature = HashSet.ofAll(declared().map(Tuple2::_1));
        assertEquals(NO_FEATURE, all.diff(withFeature));
    }

    @Test
    void aFeatureThatIsOnOrOffBringsPanesOnlyToItsOwnScreen() {
        // A screen lays its panes out by its whole list: one gone from the middle would shift the heights of those
        // below it, so a gated pane goes only where its screen goes with it (ADR 211).
        assertEquals(List.empty(), strayPanes(Features.running(Option.none())));
    }

    @Test
    void aGatedFeatureBringingAPaneToAnotherScreenIsCaught() {
        Feature forge = Feature.of()
                .pane(Screen.REPOSITORY, context -> {
                    throw new AssertionError("not made here");
                })
                .applying(new FeatureId("forge"), model -> {
                    throw new AssertionError("not detected here");
                });

        assertEquals(List.of("forge brings a pane to repository"), strayPanes(List.of(forge)));
    }

    /**
     * The panes of the features that are on or off for a repository brought to a screen that is not theirs.
     */
    private static List<String> strayPanes(List<Feature> features) {
        return features.flatMap(feature -> feature.applying()
                .toList()
                .flatMap(applying -> feature.panes()
                        .filter(pane -> !pane.screen().feature().contains(applying.id()))
                        .map(pane -> applying.id().value() + " brings a pane to "
                                + pane.screen().id())));
    }
}
