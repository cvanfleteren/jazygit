package net.vanfleteren.jazygit.core.repo;

import io.vavr.control.Option;
import java.util.regex.Pattern;

/**
 * A git tag, such as {@code v1.0}.
 */
public record Tag(String name) {

    /**
     * Where git keeps the tags: a tag named in full is {@code refs/tags/<name>}.
     */
    public static final String TAGS = "refs/tags/";

    // What git check-ref-format allows in no ref: a control character, a space, ~ ^ : ? * [ \, two dots, @{, a slash
    // at an end or twice in a row, a component that starts with a dot or ends in .lock, and a dot at the end.
    private static final Pattern NOT_IN_A_REF =
            Pattern.compile("[\\x00-\\x20\\x7f~^:?*\\[\\\\]|\\.\\.|@\\{|^/|/$|//|(^|/)\\.|\\.lock(/|$)|\\.$");

    /**
     * The tag {@code text} names, ignoring surrounding whitespace; none when git would not take it as the name of a
     * tag ({@code git check-ref-format}), and when it starts with {@code -}, which git would read as an option, or is
     * {@code @}.
     */
    public static Option<Tag> parse(String text) {
        String stripped = text.strip();
        return stripped.isEmpty()
                        || stripped.startsWith("-")
                        || stripped.equals("@")
                        || NOT_IN_A_REF.matcher(stripped).find()
                ? Option.none()
                : Option.of(new Tag(stripped));
    }

    /**
     * The tag named in full, {@code refs/tags/<name>}, so that a branch of the same name is not taken for it (ADR
     * 40).
     */
    public String ref() {
        return TAGS + name;
    }
}
