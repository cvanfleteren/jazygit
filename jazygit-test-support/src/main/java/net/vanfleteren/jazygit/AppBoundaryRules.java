package net.vanfleteren.jazygit;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.*;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.regex.Pattern;

/**
 * Rules about module boundaries: which modules can see which other modules, and what each module is allowed to use.
 * These rules enforce the layered architecture where the kernel knows git but not forges, features are isolated,
 * and libraries don't leak upward.
 */
public final class AppBoundaryRules {

    static final String ROOT = AppPredicates.ROOT;
    static final String GH_BRANCH = ROOT + ".core.gh.model.ForgeBranch";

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
     * How the settings file is read and written stays inside the settings.
     */
    @ArchTest
    static final ArchRule onlyTheSettingsReadToml = noClasses()
            .that()
            .resideOutsideOfPackage("..jazygit.kernel.settings..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.electronwill.nightconfig..")
            .allowEmptyShould(true);

    /**
     * JSON is read through lib-json's {@code Json} and {@code Decoder}; Parsson, which comes along with it, is
     * not used here (ADR 42).
     */
    @ArchTest
    static final ArchRule nothingUsesParsson = noClasses()
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("jakarta.json..", "org.eclipse.parsson..")
            .allowEmptyShould(true);

    /**
     * YAML is read through lib-yaml's {@code YamlTree}; SnakeYAML, which comes along with it, is not used here
     * (ADR 123).
     */
    @ArchTest
    static final ArchRule nothingUsesSnakeYaml = noClasses()
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.snakeyaml..")
            .allowEmptyShould(true);

    /**
     * How the command line is read stays inside the cli package.
     */
    @ArchTest
    static final ArchRule onlyTheCliUsesPicocli = noClasses()
            .that()
            .resideOutsideOfPackage("..jazygit.app.cli..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("picocli..")
            .allowEmptyShould(true);

    /**
     * The application reaches git through a {@code Git} and its roles, which {@code CliGit} gives for a real
     * repository; the {@code Cli} classes behind the roles are none of its business (ADR 69).
     */
    @ArchTest
    static final ArchRule gitIsReachedThroughItsRoles = noClasses()
            .should()
            .dependOnClassesThat(resideInAPackage("..jazygit.core.git..")
                    .and(simpleNameStartingWith("Cli"))
                    .and(not(simpleName("CliGit"))))
            .allowEmptyShould(true);

    /**
     * How git is run is the business of its roles (ADR 120): of {@code git.process} the application only sees the
     * errors and the files of a repository's metadata.
     */
    @ArchTest
    static final ArchRule gitKeepsHowItRunsToItself = noClasses()
            .should()
            .dependOnClassesThat(resideInAPackage("..jazygit.core.git.process..")
                    .and(not(AppPredicates.named(
                            Pattern.quote(ROOT + ".core.git.process.") + "(GitError|GitFailure|HeadFile)(\\$.*)?"))))
            .allowEmptyShould(true);

    /**
     * The application reaches GitHub through a {@code GitHub} and its roles, which {@code CliGitHub} gives for a real
     * repository; the {@code Cli} classes behind the roles are none of its business (ADR 114).
     */
    @ArchTest
    static final ArchRule gitHubIsReachedThroughItsRoles = noClasses()
            .should()
            .dependOnClassesThat(resideInAPackage("..jazygit.core.gh..")
                    .and(simpleNameStartingWith("Cli"))
                    .and(not(simpleName("CliGitHub"))))
            .allowEmptyShould(true);

    /**
     * The kernel names no forge (ADR 167, 169, 171, 174): what GitHub or Forgejo reports, its screen, its stack, its errors and its
     * review threads are {@code features-github}'s, which reaches the kernel through what the kernel declares, as a
     * part, a service of the environment or a hook. The remarks the kernel draws are its own.
     */
    @ArchTest
    static final ArchRule theKernelNamesNoForge = noClasses()
            .that()
            .resideInAPackage("..jazygit.kernel..")
            .should()
            .dependOnClassesThat(resideInAnyPackage(
                    "..jazygit.core.gh..",
                    "..jazygit.features.github..",
                    "..jazygit.features.githubbuilds..",
                    "..jazygit.core.forgejo..",
                    "..jazygit.features.forgejo.."))
            .allowEmptyShould(true);

    /**
     * The flows every forge has name no forge (ADR 209): each forge gives them what is its own through a port, so that
     * either forge can be deleted while they stay.
     */
    @ArchTest
    static final ArchRule theForgeFlowsNameNoForge = noClasses()
            .that()
            .resideInAPackage("..jazygit.features.forge..")
            .should()
            .dependOnClassesThat(resideInAnyPackage(
                    "..jazygit.core.gh..",
                    "..jazygit.features.github..",
                    "..jazygit.features.githubbuilds..",
                    "..jazygit.core.forgejo..",
                    "..jazygit.features.forgejo.."))
            .allowEmptyShould(true);

    /**
     * How gh is asked is the business of its roles (ADR 120): the GraphQL their queries share, and the process that
     * runs gh. Of {@code gh.process} the application only sees the errors and the token.
     */
    @ArchTest
    static final ArchRule gitHubKeepsHowItAsksToItself = noClasses()
            .should()
            .dependOnClassesThat(resideInAPackage("..jazygit.core.gh.graphql..")
                    .or(resideInAPackage("..jazygit.core.gh.process..")
                            .and(not(AppPredicates.named(Pattern.quote(ROOT + ".core.gh.process.")
                                    + "(GhError|GhFailure|GhToken)(\\$.*)?")))))
            .allowEmptyShould(true);

    /**
     * {@code Exec} is the only place that starts a program.
     */
    @ArchTest
    static final ArchRule onlyExecStartsPrograms = noClasses()
            .that()
            .resideOutsideOfPackage("..jazygit.core.process..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.zeroturnaround.exec..")
            .orShould()
            .dependOnClassesThat()
            .belongToAnyOf(ProcessBuilder.class)
            .orShould()
            .callMethod(Runtime.class, "exec", String.class)
            .allowEmptyShould(true);

    /**
     * A feature or the kernel starts a program the user set, as an editor or an agent, through the kernel's
     * {@code ProgramLauncher}, not by running it itself, nor through git (ADR 183). What opens a link in the browser,
     * as Forgejo's {@code Browser}, is not yet one of those programs.
     */
    @ArchTest
    static final ArchRule programsAreStartedThroughTheLauncher = noClasses()
            .that()
            .resideInAnyPackage("..jazygit.features..", "..jazygit.kernel..")
            .and()
            .resideOutsideOfPackage("..jazygit.kernel.state.launch..")
            .and()
            .doNotHaveSimpleName("Browser")
            .should()
            .callMethod(ROOT + ".core.process.Exec", "interactive", "java.nio.file.Path", "io.vavr.collection.List")
            .orShould()
            .callMethod(
                    ROOT + ".core.process.Exec",
                    "launch",
                    "java.nio.file.Path",
                    "io.vavr.collection.List",
                    "java.time.Duration")
            .allowEmptyShould(true);

    /**
     * Only {@code OnGitHub} names a branch for gh, from the branch on its remote, so the name of a local branch is not
     * handed to gh for it (ADR 40). A constructor reference, {@code ForgeBranch::new}, is an access too, so it counts as
     * a call does.
     */
    @ArchTest
    static final ArchRule onlyOnGitHubNamesBranchesForGh = noClasses()
            .that()
            .doNotHaveFullyQualifiedName(ROOT + ".features.github.OnGitHub")
            .should()
            .accessTargetWhere(DescribedPredicate.describe(
                    "a constructor of ForgeBranch",
                    access -> access.getTargetOwner().getName().equals(GH_BRANCH)
                            && access.getName().equals("<init>")))
            .allowEmptyShould(true);

    /**
     * Rendering never talks to git or gh: the views only draw the model, and send messages.
     */
    @ArchTest
    static final ArchRule viewsDoNotRunGitOrGh = noClasses()
            .that()
            .resideInAnyPackage(
                    "..jazygit.kernel.toolkit..",
                    "..jazygit.kernel.toolkit..",
                    "..jazygit.kernel.ui..",
                    "..jazygit.kernel.content..",
                    "..jazygit.app.keys..")
            .or()
            .haveNameMatching(DIALOGS)
            .or()
            .resideInAnyPackage(FEATURE_CONTENT)
            .should()
            .dependOnClassesThat(AppPredicates.runsGitOrGh())
            .allowEmptyShould(true);

    /**
     * Translated text and the terminal UI belong to the views: the ui, the keys of the app, the dialogs of the
     * features and the app itself.
     */
    @ArchTest
    static final ArchRule onlyViewsUseI18nOrTamboUi = noClasses()
            .that()
            .resideOutsideOfPackages(
                    "..jazygit.kernel.toolkit..",
                    "..jazygit.kernel.toolkit..",
                    "..jazygit.kernel.ui..",
                    "..jazygit.kernel.content..",
                    "..jazygit.app.keys..")
            .and()
            .resideOutsideOfPackage(ROOT + ".app")
            .and()
            .haveNameNotMatching(DIALOGS)
            .and()
            .resideOutsideOfPackages(FEATURE_CONTENT)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..jazygit.kernel.toolkit.i18n..", "dev.tamboui..")
            .allowEmptyShould(true);

    private AppBoundaryRules() {}
}
