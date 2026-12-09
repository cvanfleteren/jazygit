package net.vanfleteren.jazygit;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.*;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Rules about purity: updates, messages, popups and the model are pure values that never run git, gh, or show
 * anything. These rules enforce that pure code stays pure.
 */
public final class AppPureRules {

    static final String ROOT = AppPredicates.ROOT;
    static final String CMD = ROOT + ".kernel.state.Cmd";
    static final String MSG = ROOT + ".kernel.state.Msg";
    static final String PROGRAM = ROOT + ".kernel.state.Program";
    static final String START_APP = ROOT + ".app.StartApp";

    // The updates, the messages, the popups and the model, which are pure; nested classes included.
    static final String PURE =
            ".*\\.(\\w*(Update|Msg|Popup)|Model|Preview|Loadable|AppError|Phrase|Operation|LogEntry|CommandLog)(\\$.*)?";

    // The dialogs of the features, which are views; nested classes included.
    static final String DIALOGS = ".*Dialogs?(\\$.*)?";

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
     * The updates, the messages they handle, the popups and the model are pure: running git or gh is left to
     * the commands, showing anything to the views. The commands that ran are only passed on as data.
     */
    @ArchTest
    static final ArchRule updatesArePure = noClasses()
            .that()
            .haveNameMatching(PURE)
            .should()
            .dependOnClassesThat(AppPredicates.effects())
            .orShould()
            .accessTargetWhere(AppPredicates.tellsTheTimeOrChance())
            .allowEmptyShould(true);

    /**
     * A feature's errors are pure values, as the core's are: saying themselves runs nothing, and reads neither the
     * clock nor chance.
     */
    @ArchTest
    static final ArchRule featureErrorsArePure = noClasses()
            .that()
            .areAssignableTo(ROOT + ".kernel.state.AppError")
            .should()
            .dependOnClassesThat(AppPredicates.effects())
            .orShould()
            .accessTargetWhere(AppPredicates.tellsTheTimeOrChance())
            .allowEmptyShould(true);

    /**
     * The updates make commands; only the program runs them, and {@code StartApp} those of the start screen (ADR 28).
     * A command may run another, as part of itself. A method reference, {@code Cmd::run}, is an access too, so it
     * counts as a call does.
     */
    @ArchTest
    static final ArchRule onlyTheProgramRunsCommands = noClasses()
            .that()
            .haveNameNotMatching("(" + java.util.regex.Pattern.quote(PROGRAM) + "|"
                    + java.util.regex.Pattern.quote(START_APP) + ")(\\$.*)?")
            .and()
            .areNotAssignableTo(CMD)
            .should()
            .accessTargetWhere(DescribedPredicate.describe(
                    "Cmd.run or GitOperationCmd.perform",
                    access -> access.getTargetOwner().isAssignableTo(CMD)
                            && (access.getName().equals("run")
                                    || access.getName().equals("perform"))))
            .allowEmptyShould(true);

    /**
     * The views and the keys only send messages: they neither make commands nor apply a message themselves. They may
     * read one, as the data it is. A reference, {@code Msg::apply} or a command's {@code ::new}, counts as a call
     * does.
     */
    @ArchTest
    static final ArchRule viewsOnlySendMessages = noClasses()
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
            .or()
            .haveSimpleNameEndingWith("Keys")
            .should()
            .accessTargetWhere(DescribedPredicate.describe(
                    "a constructor of a command, or Msg.apply",
                    access -> access.getTargetOwner().isAssignableTo(CMD)
                                    && access.getName().equals(JavaConstructor.CONSTRUCTOR_NAME)
                            || access.getTargetOwner().isAssignableTo(MSG)
                                    && access.getName().equals("apply")))
            .allowEmptyShould(true);

    /**
     * A pure method returns what it works out: one that returns nothing could only have done something.
     */
    @ArchTest
    static final ArchRule pureCodeReturnsValues = noMethods()
            .that()
            .areDeclaredInClassesThat()
            .haveNameMatching(PURE)
            .and()
            .doNotHaveModifier(JavaModifier.SYNTHETIC)
            .should()
            .haveRawReturnType(void.class)
            .allowEmptyShould(true);

    /**
     * Pure code fails with a value, never by throwing. The {@code MatchException} the compiler adds to a switch over a
     * sealed type is never thrown. A constructor reference, {@code IllegalStateException::new}, counts as a call does.
     */
    @ArchTest
    static final ArchRule pureCodeThrowsNothing = noClasses()
            .that()
            .haveNameMatching(PURE)
            .should()
            .accessTargetWhere(DescribedPredicate.describe(
                    "a constructor of an exception",
                    access -> access.getName().equals(JavaConstructor.CONSTRUCTOR_NAME)
                            && access.getTargetOwner().isAssignableTo(Throwable.class)
                            && !access.getTargetOwner().isEquivalentTo(MatchException.class)))
            .allowEmptyShould(true);

    /**
     * Nor through {@code Require}, which throws for it. Named as text, as the base is not below test-support.
     */
    @ArchTest
    static final ArchRule pureCodeRequiresNothing = noClasses()
            .that()
            .haveNameMatching(PURE)
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("net.vanfleteren.jazygit.lib.base.Require")
            .allowEmptyShould(true);

    /**
     * The commands report how they failed as messages: none declares an exception.
     */
    @ArchTest
    static final ArchRule commandsDeclareNoExceptions = methods()
            .that()
            .areDeclaredInClassesThat()
            .areAssignableTo(CMD)
            .and()
            .doNotHaveModifier(JavaModifier.SYNTHETIC)
            .should(ArchCondition.from(DescribedPredicate.describe(
                    "declare no exception",
                    method -> method.getThrowsClause().getTypes().stream()
                            .noneMatch(thrown -> thrown.isAssignableTo(Exception.class)))))
            .allowEmptyShould(true);

    /**
     * The model and the updates make new collections, never fill one in. A constructor reference,
     * {@code ArrayList::new}, counts as a call does.
     */
    @ArchTest
    static final ArchRule pureCodeFillsNoCollections = noClasses()
            .that()
            .resideInAnyPackage(PURE_PACKAGES)
            .and()
            .doNotHaveFullyQualifiedName(PROGRAM)
            .and()
            .haveNameNotMatching(DIALOGS)
            .and()
            .resideOutsideOfPackages(FEATURE_CONTENT)
            .should()
            .accessTargetWhere(DescribedPredicate.describe(
                    "a constructor of a collection that changes or a StringBuilder",
                    access -> access.getName().equals(JavaConstructor.CONSTRUCTOR_NAME)
                            && Values.mutable().test(access.getTargetOwner())))
            .allowEmptyShould(true);

    private AppPureRules() {}
}
