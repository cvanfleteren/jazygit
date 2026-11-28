package net.vanfleteren.jazygit.core.repo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;

/**
 * Which text names a tag, as git check-ref-format has it.
 */
class TagTest {

    @Test
    void parseAcceptsAnOrdinaryNameWithoutTheSpaceAroundIt() {
        assertEquals(Option.of(new Tag("v1.2.3")), Tag.parse(" v1.2.3 "));
        assertEquals(Option.of(new Tag("release/2026-11")), Tag.parse("release/2026-11"));
    }

    @Test
    void parseRejectsANameThatGitWouldReadAsAnOption() {
        assertEquals(Option.none(), Tag.parse("-f"));
        assertEquals(Option.none(), Tag.parse("--delete"));
    }

    @Test
    void parseRejectsWhatGitAllowsInNoRef() {
        List<String> refused = List.of(
                "",
                "  ",
                "@",
                "a b",
                "a\tb",
                "a..b",
                "a~1",
                "a^",
                "a:b",
                "a?",
                "a*",
                "a[b",
                "a\\b",
                "a@{1}",
                "/a",
                "a/",
                "a//b",
                ".a",
                "a/.b",
                "a.lock",
                "a.lock/b",
                "a.",
                "a\u0001b");

        assertEquals(refused.map(text -> Option.<Tag>none()), refused.map(Tag::parse));
    }

    @Test
    void parseAcceptsWhatOnlyLooksOdd() {
        assertEquals(Option.of(new Tag("a.b@c")), Tag.parse("a.b@c"));
        assertEquals(Option.of(new Tag("a.locked")), Tag.parse("a.locked"));
    }

    @Test
    void theRefNamesTheTagInFull() {
        assertEquals("refs/tags/v1", new Tag("v1").ref());
    }
}
