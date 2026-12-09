package net.vanfleteren.jazygit.kernel.toolkit;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;
import com.tngtech.archunit.lang.ArchRule;
import net.vanfleteren.jazygit.AppRules;

/**
 * The rules of kernel-toolkit: those of the whole application, and that its parts depend on each other one way. That
 * it knows no model, no git and no view, the compiler sees to (ADR 225).
 */
@AnalyzeClasses(
        packages = "net.vanfleteren.jazygit.kernel.toolkit",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ToolkitArchitectureTest {

    @ArchTest
    static final ArchTests appRules = ArchTests.in(AppRules.class);

    /**
     * The parts of the toolkit, each a subpackage of it, depend on each other one way only: Markdown on the text and
     * its lookup, the text on the lookup.
     */
    @ArchTest
    static final ArchRule partsAreFreeOfCycles = slices().matching("net.vanfleteren.jazygit.kernel.toolkit.(*)..")
            .should()
            .beFreeOfCycles();
}
