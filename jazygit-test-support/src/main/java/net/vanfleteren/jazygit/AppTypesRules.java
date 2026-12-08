package net.vanfleteren.jazygit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Rules about value types: messages and errors are sealed, bodies are records. These rules enforce that the
 * value types in the application are designed for exhaustiveness and equality.
 */
public final class AppTypesRules {

    static final String ROOT = AppPredicates.ROOT;
    static final String MSG = ROOT + ".kernel.state.Msg";
    static final String CMD = ROOT + ".kernel.state.Cmd";
    static final String POPUP = ROOT + ".kernel.state.popup.Popup";
    static final String BODY = ROOT + ".kernel.ui.content.Body";
    static final String APP_ERROR = ROOT + ".kernel.state.AppError";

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
            .should(ArchCondition.from(DescribedPredicate.describe(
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
            .should(ArchCondition.from(DescribedPredicate.describe(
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
            .should(ArchCondition.from(DescribedPredicate.describe(
                    "implement AppError through the sealed error interface of their feature",
                    type -> type.getRawInterfaces().stream()
                            .noneMatch(face -> face.getName().equals(APP_ERROR)))))
            .allowEmptyShould(true);

    private AppTypesRules() {}
}
