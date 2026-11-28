package net.vanfleteren.jazygit.core.repo;

import io.vavr.control.Option;
import java.time.Instant;

/**
 * A tag of the repository, as the tags tab of the branches pane lists it (ADR 216): the commit it is on, and, for an
 * annotated tag, what its tag object says.
 *
 * @param tag        the tag
 * @param commit     the commit it points at, through its tag object when it is annotated
 * @param annotation what the tag object says; none for a lightweight tag, which is a ref to the commit only
 * @param date       when it was made, for an annotated tag; when its commit was, for a lightweight one, which has no
 *                   date of its own
 * @param subject    the first line of its message, for an annotated tag; of its commit's, for a lightweight one
 */
public record TagEntry(Tag tag, Sha commit, Option<Annotation> annotation, Instant date, String subject) {

    /**
     * The name of the tag.
     */
    public String name() {
        return tag.name();
    }

    /**
     * Whether it is an annotated tag, with a tag object of its own, as {@code git tag -a} makes.
     */
    public boolean annotated() {
        return annotation.isDefined();
    }

    /**
     * What the tag object of an annotated tag says.
     *
     * @param object  the tag object
     * @param tagger  who made it, as git records the tagger's name; empty when it records none
     * @param message its whole message, the subject first, without a signature
     */
    public record Annotation(Sha object, String tagger, String message) {}
}
