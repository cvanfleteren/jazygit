package net.vanfleteren.jazygit.app;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.collection.Set;
import io.vavr.control.Try;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import net.vanfleteren.jazygit.app.keys.Features;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Each forge can be deleted (ADR 171, 173, 174): removing its modules, their lines in the poms and the line of its
 * feature in {@link Features}, leaves an app that builds. This test checks that nothing else names them, in place of
 * a build of a copy with them deleted:
 *
 * <ul>
 *   <li>no class but the forge's own and {@link Features} uses a class of the forge's, in the main code of every module
 *       and in the tests on the app's classpath, those of the app and the test-jars it uses; nor does another forge;
 *   <li>{@link Features} uses the forge only by reading its {@code FEATURE}, on a line of its own, and imports it on
 *       another;
 *   <li>the poms name the forge's modules only as a module of their parent, as a dependency of the app and in the
 *       dependency management of the parent pom, so that no other module can use them, in its main code or its tests;
 *   <li>no other file of a module, as a service file, names a class of the forge's.
 * </ul>
 *
 * <p>That the app works without them its own tests show: they run without the forges ({@code jazygit.without}, set in
 * the pom), as GitHub's tests of the whole app are in {@code jazygit-github-app-tests}.
 */
class ForgesDeletableTest {

    /**
     * A forge that can be deleted.
     *
     * @param name      how its classes are named, as {@code GitHub} in {@code GitHubFeature}
     * @param id        the id of its feature, which {@link Features#WITHOUT} names
     * @param features  its features, by their class under the root package: its own, then those that are a part of
     *                  it in a module of their own (ADR 224), in the order {@link Features} lists them
     * @param packages  the packages of its classes
     * @param modules   its modules, by their artifact id
     * @param locations where its modules are, from the root of the repository
     */
    record Forge(
            String name,
            String id,
            List<String> features,
            List<String> packages,
            Set<String> modules,
            List<Path> locations) {

        List<String> featureClasses() {
            return features.map(each -> "net.vanfleteren.jazygit." + each);
        }

        String[] archPackages() {
            return packages.map(each -> "..jazygit." + each + "..").toJavaArray(String[]::new);
        }

        String packagePattern() {
            return "net\\.vanfleteren\\.jazygit\\.("
                    + packages.map(each -> each.replace(".", "\\.")).mkString("|") + ")(\\..*)?";
        }
    }

    /**
     * The forges, each named by its name in the report. The ids are spelled out, as naming {@code GitHubFeature.ID}
     * would use the forge.
     */
    static java.util.stream.Stream<Named<Forge>> forges() {
        return List.of(
                        new Forge(
                                "GitHub",
                                "github",
                                List.of("features.github.GitHubFeature", "features.githubbuilds.GitHubBuildsFeature"),
                                List.of("features.github", "features.githubbuilds", "core.gh"),
                                HashSet.of(
                                        "features-github",
                                        "features-github-builds",
                                        "core-gh",
                                        "jazygit-github-app-tests"),
                                List.of(
                                        Path.of("jazygit-features", "features-github"),
                                        Path.of("jazygit-features", "features-github-builds"),
                                        Path.of("jazygit-core", "core-gh"),
                                        Path.of("jazygit-github-app-tests"))),
                        new Forge(
                                "Forgejo",
                                "forgejo",
                                List.of("features.forgejo.ForgejoFeature"),
                                List.of("features.forgejo", "core.forgejo"),
                                HashSet.of("features-forgejo", "core-forgejo"),
                                List.of(
                                        Path.of("jazygit-features", "features-forgejo"),
                                        Path.of("jazygit-core", "core-forgejo"))))
                .map(forge -> Named.of(forge.name(), forge))
                .toJavaStream();
    }

    /**
     * The poms that list the forges' modules as theirs, and those that depend on them, from the root of the repository.
     */
    private static final Set<Path> LISTING =
            HashSet.of(Path.of("pom.xml"), Path.of("jazygit-features", "pom.xml"), Path.of("jazygit-core", "pom.xml"));

    private static final Set<Path> DEPENDING = HashSet.of(Path.of("pom.xml"), Path.of("jazygit-app", "pom.xml"));

    private static final JavaClasses CLASSES = new ClassFileImporter().importPackages("net.vanfleteren.jazygit");

    /**
     * The root of the repository: the app's module is right under it, and the tests run in that module.
     */
    private static final Path ROOT = Path.of("").toAbsolutePath().getParent();

    @ParameterizedTest
    @MethodSource("forges")
    void onlyTheForgeAndTheListOfTheFeaturesUseIt(Forge forge) {
        noClasses()
                .that()
                .resideOutsideOfPackages(forge.archPackages())
                .and()
                .doNotBelongToAnyOf(Features.class)
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(forge.archPackages())
                .because(forge.name() + " can be deleted (ADR 171, 174)")
                .check(CLASSES);
    }

    @ParameterizedTest
    @MethodSource("forges")
    void theListOfTheFeaturesOnlyReadsTheForgesFeature(Forge forge) {
        classes()
                .that()
                .belongToAnyOf(Features.class)
                .should(useOnlyThroughItsFeature(forge))
                .check(CLASSES);
    }

    @ParameterizedTest
    @MethodSource("forges")
    void theListOfTheFeaturesNamesTheForgeOnTwoLinesOfItsOwn(Forge forge) throws IOException {
        Path source = ROOT.resolve(
                Path.of("jazygit-app", "src", "main", "java", "net", "vanfleteren", "jazygit", "app", "keys"));
        List<String> naming = List.ofAll(Files.readAllLines(source.resolve("Features.java"), StandardCharsets.UTF_8))
                .map(String::strip)
                .filter(line -> line.contains(forge.name()));
        assertEquals(
                forge.featureClasses()
                        .map(feature -> "import " + feature + ";")
                        .appendAll(forge.featureClasses()
                                .map(feature -> feature.substring(feature.lastIndexOf('.') + 1) + ".FEATURE,")),
                naming);
    }

    @ParameterizedTest
    @MethodSource("forges")
    void thePomsNameTheForgeOnlyToListItsModulesAndForTheAppToDependOnThem(Forge forge) {
        List<Path> poms = poms(forge);
        assertTrue(poms.contains(ROOT.resolve("pom.xml")), "the poms are read from the root of the repository");
        List<String> wrong = poms.flatMap(pom -> namings(forge, pom)
                .filter(naming -> !allowed(ROOT.relativize(pom), naming))
                .map(naming -> ROOT.relativize(pom) + ": " + naming.path()));
        assertEquals(List.empty(), wrong);
    }

    @ParameterizedTest
    @MethodSource("forges")
    void noOtherFileOfAModuleNamesAClassOfTheForges(Forge forge) {
        List<String> naming = files(forge)
                .filter(file -> !file.getFileName().toString().endsWith(".java"))
                .filter(file -> !file.getFileName().toString().equals("pom.xml"))
                .filter(file -> Try.of(() -> Files.readString(file, StandardCharsets.UTF_8))
                        .map(text -> forge.packages().exists(each -> text.contains("jazygit." + each)))
                        .getOrElse(false))
                .map(file -> ROOT.relativize(file).toString());
        assertEquals(List.empty(), naming);
    }

    /**
     * The app's tests prove it works without the forge only if they run without it: the pom sets
     * {@link Features#WITHOUT}. That the id spelled out in {@link #forges()} is still the forge's is checked too, else
     * the pom would leave out nothing.
     */
    @ParameterizedTest
    @MethodSource("forges")
    void theAppsTestsRunWithoutTheForge(Forge forge) {
        assertTrue(
                Features.ids().contains(forge.id()),
                forge.id() + " is " + forge.name() + "'s id, as the pom says (ADR 173, 174)");
        assertTrue(
                Features.ALL.forAll(feature -> feature.applying()
                        .forAll(applying -> !applying.id().value().equals(forge.id()))),
                "jazygit-app's surefire sets " + Features.WITHOUT + " to name " + forge.id() + " (ADR 173, 174)");
    }

    private static ArchCondition<JavaClass> useOnlyThroughItsFeature(Forge forge) {
        return new ArchCondition<>("use " + forge.name() + " only by reading the FEATURE of "
                + forge.featureClasses().mkString(", ")) {
            @Override
            public void check(JavaClass type, ConditionEvents events) {
                List<Dependency> forges = List.ofAll(type.getDirectDependenciesFromSelf())
                        .filter(dependency ->
                                dependency.getTargetClass().getPackageName().matches(forge.packagePattern()));
                forges.reject(dependency -> readsTheFeature(forge, dependency))
                        .forEach(dependency ->
                                events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription())));
                if (forges.isEmpty()) {
                    events.add(SimpleConditionEvent.violated(type, type.getName() + " does not list " + forge.name()));
                }
            }
        };
    }

    private static boolean readsTheFeature(Forge forge, Dependency dependency) {
        return forge.featureClasses()
                .exists(feature -> dependency.getTargetClass().getName().equals(feature)
                        && dependency.getDescription().contains("gets field <" + feature + ".FEATURE>"));
    }

    /**
     * Where a pom names one of a forge's modules: the element that names it, its parent and its grandparent.
     */
    private record Naming(String module, String element, String parent, String grandparent) {

        /**
         * Where the naming is, as the failure of the test of the poms shows it.
         */
        String path() {
            return grandparent + "/" + parent + "/" + element + " " + module;
        }
    }

    private static boolean allowed(Path pom, Naming naming) {
        boolean listed = naming.element().equals("module") && LISTING.contains(pom);
        boolean dependedOn = naming.element().equals("artifactId")
                && naming.parent().equals("dependency")
                && DEPENDING.contains(pom)
                && (!pom.equals(Path.of("pom.xml")) || naming.grandparent().equals("dependencies"));
        return listed || dependedOn;
    }

    /**
     * Where {@code pom} names one of the modules of {@code forge}.
     */
    private static List<Naming> namings(Forge forge, Path pom) {
        Element root = Try.of(() -> DocumentBuilderFactory.newInstance()
                        .newDocumentBuilder()
                        .parse(pom.toFile())
                        .getDocumentElement())
                .get();
        return elements(root)
                .filter(element ->
                        forge.modules().contains(element.getTextContent().strip())
                                && !element.getTagName().equals("project"))
                .filter(element -> element.getChildNodes().getLength() == 1)
                .map(element -> new Naming(
                        element.getTextContent().strip(),
                        element.getTagName(),
                        tagName(element.getParentNode()),
                        tagName(element.getParentNode().getParentNode())));
    }

    private static String tagName(Node node) {
        return node instanceof Element element ? element.getTagName() : "";
    }

    private static List<Element> elements(Element element) {
        NodeList children = element.getChildNodes();
        List<Element> nested = List.range(0, children.getLength())
                .map(children::item)
                .filter(Element.class::isInstance)
                .map(Element.class::cast);
        return List.of(element).appendAll(nested.flatMap(ForgesDeletableTest::elements));
    }

    /**
     * The poms of the modules but the forge's, which list them as theirs or depend on them.
     */
    private static List<Path> poms(Forge forge) {
        return walk(forge).filter(file -> file.getFileName().toString().equals("pom.xml"));
    }

    /**
     * The files of the modules but the forge's, under their sources.
     */
    private static List<Path> files(Forge forge) {
        return walk(forge).filter(file -> ROOT.relativize(file).toString().contains("src"));
    }

    /**
     * Every file of the repository but the forge's modules, what the build makes and what is hidden.
     */
    private static List<Path> walk(Forge forge) {
        return walk(ROOT, HashSet.ofAll(forge.locations().map(ROOT::resolve)));
    }

    /**
     * The files under {@code directory}, but in the directories skipped, made or hidden, which it does not enter: the
     * checkout's {@code .git} and the worktrees under {@code .claude} hold fifty times the files of the sources.
     */
    private static List<Path> walk(Path directory, Set<Path> skipped) {
        try (Stream<Path> children = Files.list(directory)) {
            return List.ofAll(children).flatMap(child -> {
                if (Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
                    return entered(child, skipped) ? walk(child, skipped) : List.empty();
                }
                return Files.isRegularFile(child) ? List.of(child) : List.empty();
            });
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean entered(Path directory, Set<Path> skipped) {
        String name = directory.getFileName().toString();
        return !skipped.contains(directory)
                && !name.startsWith(".")
                && !name.equals("target")
                && !name.equals("node_modules");
    }
}
