package net.vanfleteren.jazygit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import io.vavr.Tuple;
import io.vavr.Tuple2;
import io.vavr.collection.List;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;

/**
 * {@link AppImmutabilityRules#whatAValueHoldsIsNamed} finds a tuple or an {@code Option<Option<…>>} wherever a signature holds it,
 * its type arguments too, and leaves a tuple within a method alone.
 */
class WhatAValueHoldsIsNamedTest {

    @Test
    void aTupleInAFieldIsCaught() {
        assertTrue(violated(TupleField.class));
    }

    @Test
    void aTupleAmongTheTypeArgumentsOfAParameterIsCaught() {
        assertTrue(violated(TupleParameter.class));
    }

    @Test
    void anOptionOfAnOptionReturnedIsCaught() {
        assertTrue(violated(OptionOfOption.class));
    }

    @Test
    void aTupleWithinAMethodIsLeftAlone() {
        assertFalse(violated(TupleInside.class));
    }

    private static boolean violated(Class<?> type) {
        return AppImmutabilityRules.whatAValueHoldsIsNamed
                .evaluate(new ClassFileImporter().importClasses(type))
                .hasViolation();
    }

    record TupleField(Tuple2<String, Integer> pair) {}

    static final class TupleParameter {

        static int count(List<Tuple2<String, Integer>> pairs) {
            return pairs.size();
        }
    }

    static final class OptionOfOption {

        static Option<Option<String>> nested() {
            return Option.none();
        }
    }

    static final class TupleInside {

        static int total(List<Integer> values) {
            return values.foldLeft(Tuple.of(0, 0), (done, value) -> Tuple.of(done._1() + value, done._2() + 1))
                    ._1();
        }
    }
}
