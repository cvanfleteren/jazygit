package net.vanfleteren.jazygit;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.*;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaGenericArrayType;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.domain.JavaWildcardType;
import java.util.Collection;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The predicates and type checks that the architecture rules of the application and of the core share: what runs git
 * or gh, what has effects, what tells the time or chance, what a value holds. Each is {@code package-private}, used
 * by {@link AppRules}, {@link AppPureRules}, {@link AppBoundaryRules} and {@link AppImmutabilityRules}, and by
 * {@link CoreRules}.
 */
final class AppPredicates {

    static final String ROOT = "net.vanfleteren.jazygit";
    static final String EXECUTED_COMMAND = ROOT + ".core.process.ExecutedCommand";
    static final String MARKDOWN_IMAGE = ROOT + ".kernel.toolkit.markdown.MarkdownImage";
    static final String DECODER = ROOT + ".lib.json.Decoder";
    static final String OPTION = "io.vavr.control.Option";

    private AppPredicates() {}

    /**
     * The classes whose full name, nested ones with their {@code $}, matches {@code regex}.
     */
    static DescribedPredicate<JavaClass> named(String regex) {
        return DescribedPredicate.describe(
                "named " + regex, type -> type.getName().matches(regex));
    }

    /**
     * The classes of git and gh, but for their models and the timing of checks, which are values.
     */
    static DescribedPredicate<JavaClass> gitOrGh() {
        return resideInAnyPackage("..jazygit.core.git..", "..jazygit.core.gh..")
                .and(not(resideInAnyPackage(
                        "..jazygit.core.git.model..", "..jazygit.core.gh.model..", "..jazygit.core.gh.timing..")));
    }

    /**
     * What runs git or gh: the {@code Cli} and {@code *Process} classes of the core, and {@code Exec}.
     */
    static DescribedPredicate<JavaClass> runsGitOrGh() {
        return gitOrGh()
                .and(simpleNameStartingWith("Cli").or(simpleNameEndingWith("Process")))
                .or(resideInAnyPackage("..jazygit.core.process").and(simpleName("Exec")))
                .as("run git or gh");
    }

    /**
     * What runs git or gh, or shows something: the views, but for the keys they declare and how a picture in Markdown
     * is found, which are data (they were {@code keys} and {@code image} before the views had them, ADR 136). A
     * {@link java.nio.file.Path} is a value, which an update may hold and join; what reads the disk through it is the
     * rest of {@code java.nio.file}, and what reads the working directory is {@link #tellsTheTimeOrChance()}.
     */
    static DescribedPredicate<JavaClass> effects() {
        return gitOrGh()
                .or(resideInAnyPackage(
                                "..jazygit.core.process..",
                                "..jazygit.kernel.toolkit..",
                                "..jazygit.kernel.ui..",
                                "..jazygit.kernel.content..",
                                "dev.tamboui..",
                                "java.io..",
                                "java.nio.file..")
                        .and(not(resideInAPackage("..jazygit.kernel.ui.keys..")))
                        .and(not(JavaClass.Predicates.equivalentTo(java.nio.file.Path.class)))
                        .and(not(named(Pattern.quote(MARKDOWN_IMAGE) + "(\\$.*)?"))))
                // What asks Forgejo over HTTP (ADR 174); what it answers is values.
                .or(resideInAPackage("..jazygit.core.forgejo").and(simpleNameStartingWith("Http")))
                .or(JavaClass.Predicates.belongToAnyOf(Thread.class, ProcessBuilder.class, java.time.Clock.class))
                .and(not(named(Pattern.quote(EXECUTED_COMMAND))))
                .as("run git or gh, or show something");
    }

    /**
     * Reading the clock, the environment, the machine's defaults (its time zone, its locale, its working directory, as
     * a relative {@link java.nio.file.Path} made absolute does) or chance; a method reference, like {@code
     * Instant::now}, included.
     */
    static DescribedPredicate<JavaAccess<?>> tellsTheTimeOrChance() {
        return DescribedPredicate.describe("tell the time, read the environment or draw a random number", access -> {
            JavaClass owner = access.getTargetOwner();
            String name = access.getName();
            return owner.getPackageName().equals("java.time") && name.equals("now")
                    || owner.isEquivalentTo(System.class)
                            && Stream.of("currentTimeMillis", "nanoTime", "getenv", "getProperty", "getProperties")
                                    .anyMatch(name::equals)
                    || owner.isEquivalentTo(java.time.ZoneId.class) && name.equals("systemDefault")
                    || owner.isEquivalentTo(java.time.Clock.class) && name.startsWith("system")
                    || owner.isEquivalentTo(java.util.Locale.class) && name.equals("getDefault")
                    || owner.isEquivalentTo(java.util.TimeZone.class) && name.equals("getDefault")
                    || owner.isAssignableTo(java.nio.file.Path.class)
                            && Stream.of("toAbsolutePath", "toRealPath", "register", "toFile")
                                    .anyMatch(name::equals)
                    || owner.isEquivalentTo(Runtime.class)
                    || owner.isEquivalentTo(ProcessHandle.class)
                    || owner.isEquivalentTo(Math.class) && name.equals("random")
                    || owner.isEquivalentTo(java.util.UUID.class) && name.equals("randomUUID")
                    || owner.isAssignableTo(java.util.random.RandomGenerator.class);
        });
    }

    /**
     * Whether a method implements one of a library's own methods, so its signature follows the library's interface
     * rather than the application's rules.
     */
    static DescribedPredicate<JavaMethod> implementALibraryMethod() {
        return DescribedPredicate.describe("implement a method of a library", method -> {
            JavaClass owner = method.getOwner();
            String[] parameters = method.getRawParameterTypes().stream()
                    .map(JavaClass::getName)
                    .toArray(String[]::new);
            return Stream.concat(owner.getAllRawSuperclasses().stream(), owner.getAllRawInterfaces().stream())
                    .filter(type -> !type.getPackageName().startsWith(ROOT))
                    .anyMatch(type ->
                            type.tryGetMethod(method.getName(), parameters).isPresent());
        });
    }

    /**
     * java.util's {@code Collection} or {@code Map}, the mutable collections the rules steer away from.
     */
    static DescribedPredicate<JavaClass> javaUtilCollections() {
        return assignableTo(Collection.class).or(assignableTo(Map.class));
    }

    /**
     * Whether {@code type} is, or has among its type arguments, a vavr tuple or an {@code Option} of an {@code
     * Option}; what a {@code Decoder} decodes to is not looked at.
     */
    static boolean unnamed(JavaType type) {
        return switch (type) {
            case JavaClass raw -> tuple(raw) || raw.isArray() && unnamed(raw.getComponentType());
            case JavaParameterizedType parameterized ->
                !parameterized.toErasure().getName().equals(DECODER)
                        && (tuple(parameterized.toErasure())
                                || optionOfOption(parameterized)
                                || parameterized.getActualTypeArguments().stream()
                                        .anyMatch(AppPredicates::unnamed));
            case JavaWildcardType wildcard ->
                Stream.concat(wildcard.getUpperBounds().stream(), wildcard.getLowerBounds().stream())
                        .anyMatch(AppPredicates::unnamed);
            case JavaGenericArrayType array -> unnamed(array.getComponentType());
            default -> false;
        };
    }

    private static boolean tuple(JavaClass raw) {
        return raw.getPackageName().equals("io.vavr") && raw.getSimpleName().startsWith("Tuple");
    }

    private static boolean optionOfOption(JavaParameterizedType type) {
        return type.toErasure().getName().equals(OPTION)
                && type.getActualTypeArguments().stream()
                        .anyMatch(argument -> argument.toErasure().getName().equals(OPTION));
    }
}
