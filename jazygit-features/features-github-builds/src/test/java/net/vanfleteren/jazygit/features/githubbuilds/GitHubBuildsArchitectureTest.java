package net.vanfleteren.jazygit.features.githubbuilds;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;
import com.tngtech.archunit.lang.ArchRule;
import net.vanfleteren.jazygit.AppRules;

/**
 * The rules of features-github-builds: those of the whole application, that its panes are drawn from its parts, not
 * the other way round, and that its packages use each other without going round in a circle.
 */
@AnalyzeClasses(
        packages = "net.vanfleteren.jazygit.features.githubbuilds",
        importOptions = ImportOption.DoNotIncludeTests.class)
class GitHubBuildsArchitectureTest {

    private static final String PANES = "net.vanfleteren.jazygit.features.githubbuilds.panes..";

    @ArchTest
    static final ArchTests appRules = ArchTests.in(AppRules.class);

    /**
     * The panes use the parts of the screen, so no part uses the panes; only the feature itself hands them over
     * (ADR 167).
     */
    @ArchTest
    static final ArchRule noPartUsesThePanes = noClasses()
            .that()
            .resideInAPackage("net.vanfleteren.jazygit.features.githubbuilds.*..")
            .and()
            .resideOutsideOfPackage(PANES)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(PANES);

    /**
     * The packages under the feature use each other one way: the builds at the bottom, the screen and its content
     * above them, the panes on top. The feature itself, in the root package, wires them and is left out.
     */
    @ArchTest
    static final ArchRule partsAreFreeOfCycles = slices().matching(
                    "net.vanfleteren.jazygit.features.githubbuilds.(*)..")
            .should()
            .beFreeOfCycles();
}
