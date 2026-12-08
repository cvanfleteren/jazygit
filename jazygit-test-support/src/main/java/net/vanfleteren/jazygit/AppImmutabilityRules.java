package net.vanfleteren.jazygit;

import static com.tngtech.archunit.base.DescribedPredicate.anyElementThat;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.equivalentTo;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The rules about immutability and value design: fields are final, values are values all the way down, collections
 * are Vavr's, and what a value holds is named.
 */
public final class AppImmutabilityRules {

    static final String ROOT = AppPredicates.ROOT;
    static final String CMD = ROOT + ".kernel.state.Cmd";
    static final String MSG = ROOT + ".kernel.state.Msg";
    static final String POPUP = ROOT + ".kernel.state.popup.Popup";
    static final String BODY = ROOT + ".kernel.ui.content.Body";
    static final String APP_ERROR = ROOT + ".kernel.state.AppError";
    static final String PROGRAM = ROOT + ".kernel.state.Program";
    static final String BUG = ROOT + ".kernel.state.Failure$Bug";

    // The dialogs of the features, which are views; nested classes included.
    static final String DIALOGS = ".*Dialogs?(\\$.*)?";

    /**
     * The packages of the features, in their groups.
     */
    static final String[] FEATURES = {
        "..jazygit.features.changes..",
        "..jazygit.features.branches..",
        "..jazygit.features.forge..",
        "..jazygit.features.github..",
        "..jazygit.features.githubbuilds..",
        "..jazygit.features.forgejo..",
        "..jazygit.features.chrome.."
    };

    /**
     * The packages whose classes are values: the state, the features, the settings, the command line and the lens.
     */
    static final String[] VALUES = {
        "..jazygit.kernel.state..",
        "..jazygit.features.changes..",
        "..jazygit.features.branches..",
        "..jazygit.features.forge..",
        "..jazygit.features.github..",
        "..jazygit.features.githubbuilds..",
        "..jazygit.features.forgejo..",
        "..jazygit.features.chrome..",
        "..jazygit.kernel.settings..",
        "..jazygit.app.cli..",
        "..jazygit.lib.lens.."
    };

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
     * What happens, what is asked for and what a dialog is about are values: records, or enums.
     */
    @ArchTest
    static final ArchRule messagesCommandsAndPopupsAreValues = classes()
            .that()
            .areAssignableTo(MSG)
            .or()
            .areAssignableTo(CMD)
            .or()
            .areAssignableTo(POPUP)
            .and()
            .areNotInterfaces()
            .should()
            .beAssignableTo(Record.class)
            .orShould()
            .beAssignableTo(Enum.class)
            .allowEmptyShould(true);

    /**
     * What an area of the content panel shows is a value: a record, so two bodies that show the same are equal, as the
     * content panel draws a body anew only when it changes (ADR 152).
     */
    @ArchTest
    static final ArchRule bodiesAreRecords = classes()
            .that()
            .areAssignableTo(BODY)
            .and()
            .areNotInterfaces()
            .should()
            .beAssignableTo(Record.class)
            .allowEmptyShould(true);

    /**
     * The messages of a feature are a sealed set, so that its update switches over all of them, without a default.
     */
    @ArchTest
    static final ArchRule featureMessagesAreSealed = classes()
            .that()
            .areInterfaces()
            .and()
            .areAssignableTo(MSG)
            .and()
            .doNotHaveFullyQualifiedName(MSG)
            .and()
            .haveSimpleNameEndingWith("Msg")
            .should(ArchCondition.from(DescribedPredicate.<JavaClass>describe(
                    "be sealed", type -> type.reflect().isSealed())))
            .allowEmptyShould(true);

    /**
     * The errors of a feature are a sealed set of its own, as its messages are: the core only knows that they say
     * themselves as a phrase, so adding one changes nothing outside the feature.
     */
    @ArchTest
    static final ArchRule featureErrorsAreSealed = classes()
            .that()
            .areInterfaces()
            .and()
            .areAssignableTo(APP_ERROR)
            .and()
            .doNotHaveFullyQualifiedName(APP_ERROR)
            .should(ArchCondition.from(DescribedPredicate.<JavaClass>describe(
                    "be sealed", type -> type.reflect().isSealed())))
            .allowEmptyShould(true);

    /**
     * A feature's error is one of its sealed set: none of a feature implements {@code AppError} itself.
     */
    @ArchTest
    static final ArchRule featureErrorsGoThroughTheirSet = classes()
            .that()
            .resideInAnyPackage(FEATURES)
            .and()
            .areNotInterfaces()
            .and()
            .areAssignableTo(APP_ERROR)
            .should(ArchCondition.from(DescribedPredicate.<JavaClass>describe(
                    "implement AppError through the sealed error interface of their feature",
                    type -> type.getRawInterfaces().stream()
                            .noneMatch(face -> face.getName().equals(APP_ERROR)))))
            .allowEmptyShould(true);

    /**
     * An update is only functions: a class that cannot be made, of static methods and constants.
     */
    @ArchTest
    static final ArchRule updatesAreFunctions = classes()
            .that()
            .haveSimpleNameEndingWith("Update")
            .and()
            .areNotInterfaces()
            .should()
            .haveModifier(JavaModifier.FINAL)
            .andShould()
            .haveOnlyPrivateConstructors()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule updatesKeepNothing = fields().that()
            .areDeclaredInClassesThat()
            .haveSimpleNameEndingWith("Update")
            .should()
            .beStatic()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule updatesAreStaticMethods = methods()
            .that()
            .areDeclaredInClassesThat()
            .haveSimpleNameEndingWith("Update")
            .and()
            .areDeclaredInClassesThat()
            .areNotInterfaces()
            .should()
            .beStatic()
            .allowEmptyShould(true);

    /**
     * The model is built of values all the way down: what a field holds never changes either. A {@code Failure.Bug}
     * keeps what a command threw, to report it; the program, and what it keeps of the commands it runs, the tasks
     * that run them.
     */
    @ArchTest
    static final ArchRule valuesAreValuesAllTheWayDown = fields().that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(VALUES)
            .and()
            .areDeclaredInClassesThat()
            .haveNameNotMatching(Pattern.quote(PROGRAM) + "(\\$.*)?")
            .and()
            .areDeclaredInClassesThat()
            .doNotHaveFullyQualifiedName(BUG)
            .and()
            .areDeclaredInClassesThat()
            .haveNameNotMatching(DIALOGS)
            .and()
            .areDeclaredInClassesThat()
            .resideOutsideOfPackages(FEATURE_CONTENT)
            .and()
            .doNotHaveModifier(JavaModifier.SYNTHETIC)
            .should(Values.holdAValue())
            .allowEmptyShould(true);

    /**
     * State is never kept in a static field.
     */
    @ArchTest
    static final ArchRule staticFieldsKeepNothing = fields().that()
            .areStatic()
            .and()
            .doNotHaveModifier(JavaModifier.SYNTHETIC)
            .should()
            .beFinal()
            .andShould()
            .notHaveRawType(Values.mutable())
            .allowEmptyShould(true);

    /**
     * A missing value is Vavr's {@code Option}, but where a library's interface says otherwise: picocli fills the
     * command line in as {@code Optional}.
     */
    @ArchTest
    static final ArchRule noJavaUtilOptional = noMethods()
            .that()
            .doNotHaveModifier(JavaModifier.SYNTHETIC)
            .and(not(AppPredicates.implementALibraryMethod()))
            .and()
            .areDeclaredInClassesThat()
            .resideOutsideOfPackage("..jazygit.app.cli..")
            .should()
            .haveRawReturnType(Optional.class)
            .orShould()
            .haveRawParameterTypes(anyElementThat(equivalentTo(Optional.class)))
            .allowEmptyShould(true);

    /**
     * The model and its features are made of records and interfaces, not of classes that extend each other.
     */
    @ArchTest
    static final ArchRule noClassesExtendOthers = classes()
            .that()
            .resideInAnyPackage(PURE_PACKAGES)
            .and()
            .haveNameNotMatching(DIALOGS)
            .and()
            .resideOutsideOfPackages(FEATURE_CONTENT)
            .should(Values.extendNothing())
            .allowEmptyShould(true);

    /**
     * State changes by making new values, never by changing fields. Only the program, which holds the current
     * model, and the dialogs, which are views, keep what changes.
     */
    @ArchTest
    static final ArchRule fieldsAreFinal = fields().that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(VALUES)
            .and()
            .areDeclaredInClassesThat()
            .doNotHaveFullyQualifiedName(PROGRAM)
            .and()
            .areDeclaredInClassesThat()
            .haveNameNotMatching(DIALOGS)
            .and()
            .areDeclaredInClassesThat()
            .resideOutsideOfPackages(FEATURE_CONTENT)
            .should()
            .beFinal()
            .allowEmptyShould(true);

    /**
     * What a value holds is named: no vavr tuple and no {@code Option<Option<…>>} in a field, a record component, a
     * parameter or a return type, but a record or a sealed type that says what each part is. A tuple within a method,
     * as a fold carries, is left to it; so are the lambdas the compiler makes methods of. A {@code Decoder} may decode
     * to a tuple, as its {@code map2} … do: that is a step of reading JSON, which the decoder's user names.
     */
    @ArchTest
    static final ArchRule whatAValueHoldsIsNamed = classes().should(AppImmutabilityRules.holdWhatTheyNameOnly());

    /**
     * Collections are Vavr's, which never change: no method takes or returns one of java.util's, but where a
     * library's interface says so.
     */
    @ArchTest
    static final ArchRule noJavaUtilCollections = noMethods()
            .that()
            .doNotHaveModifier(JavaModifier.SYNTHETIC)
            .and(not(AppPredicates.implementALibraryMethod()))
            .should()
            .haveRawReturnType(AppPredicates.javaUtilCollections())
            .orShould()
            .haveRawParameterTypes(anyElementThat(AppPredicates.javaUtilCollections()))
            .allowEmptyShould(true);

    private AppImmutabilityRules() {}

    /**
     * Holds for a class none of whose fields, record components included, and none of whose methods and constructors
     * hold an unnamed shape ({@link AppPredicates#unnamed}) in their type, but those the compiler made.
     */
    static ArchCondition<com.tngtech.archunit.core.domain.JavaClass> holdWhatTheyNameOnly() {
        return new ArchCondition<>("hold no io.vavr.Tuple nor Option<Option> in a field, parameter or return type") {
            @Override
            public void check(com.tngtech.archunit.core.domain.JavaClass item, ConditionEvents events) {
                item.getFields().stream()
                        .filter(field -> !field.getModifiers().contains(JavaModifier.SYNTHETIC))
                        .filter(field -> AppPredicates.unnamed(field.getType()))
                        .forEach(field -> events.add(SimpleConditionEvent.violated(
                                field,
                                field.getFullName() + " holds "
                                        + field.getType().getName())));
                item.getCodeUnits().stream()
                        .filter(unit -> !unit.getModifiers().contains(JavaModifier.SYNTHETIC))
                        .filter(unit -> AppPredicates.unnamed(unit.getReturnType())
                                || unit.getParameterTypes().stream().anyMatch(AppPredicates::unnamed))
                        .forEach(unit -> events.add(SimpleConditionEvent.violated(
                                unit, unit.getFullName() + " takes or gives a tuple or an Option<Option>")));
            }
        };
    }
}
