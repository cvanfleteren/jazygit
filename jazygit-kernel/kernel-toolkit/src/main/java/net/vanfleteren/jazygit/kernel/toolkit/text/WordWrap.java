package net.vanfleteren.jazygit.kernel.toolkit.text;

import io.vavr.Tuple;
import io.vavr.collection.Iterator;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.function.IntPredicate;

/**
 * Where a line of text is cut to wrap it on words onto rows of a width (ADR 223): after a run of spaces, which stay at
 * the end of the row they follow, where they show as nothing; else, in a word without spaces, as code often has,
 * after its last punctuation that fits ({@link #PUNCTUATION}); a word without either where the row ends. Characters
 * are kept whole, those of more than one code point too. Unlike {@link TextWidth#wrapped}, it says where in the text
 * each row starts, so what is drawn of the text, and what is searched in it, can be cut at the same places.
 */
public final class WordWrap {

    /**
     * What a word without spaces breaks after, when it has to: what parts code, a path or a dashed word.
     */
    private static final String PUNCTUATION = ".(,/-";

    private WordWrap() {}

    /**
     * The indexes of the characters of {@code text} each row after the first starts at, wrapped on words at
     * {@code room} columns: none when it fits, or when there is no room at all.
     */
    public static List<Integer> cuts(String text, int room) {
        return room <= 0
                ? List.empty()
                : List.unfoldRight(0, at -> next(text, room, at).map(cut -> Tuple.of(cut, cut)));
    }

    /**
     * Where the row that starts at {@code at} ends, if the rest of {@code text} does not fit in {@code room} columns.
     */
    private static Option<Integer> next(String text, int room, int at) {
        // What can fit is read from a stretch of the text, not from the rest of a line of many thousands of characters,
        // each row: no character takes fewer columns than a character of a stretch this long does.
        int end = Math.min(text.length(), at + 8 * room + 16);
        String head = TextWidth.start(text.substring(at, end), room);
        int fits = at + head.length();
        if (fits == end) {
            return Option.when(end < text.length(), end);
        }
        if (fits == at) {
            // A character wider than the row takes one of its own.
            int one = at + Character.charCount(text.codePointAt(at));
            return Option.when(one < text.length(), one);
        }
        if (Character.isWhitespace(text.charAt(fits))) {
            // The word before fits whole: the spaces after it hang at the end of its row.
            int word = spacesFrom(text, fits);
            return word == text.length() ? Option.none() : Option.some(hasWord(text, at, fits) ? word : fits);
        }
        int cut = lastBreak(text, at, fits, Character::isWhitespace)
                .filter(k -> hasWord(text, at, k))
                // A word without spaces, as code often is, after its last punctuation that fits.
                .orElse(() -> lastBreak(text, at, fits, c -> PUNCTUATION.indexOf(c) >= 0)
                        .filter(k -> hasWord(text, at, k)))
                .getOrElse(fits);
        return Option.some(cut);
    }

    /**
     * The last index from {@code at} up to {@code fits} of {@code text} that comes after a character that is
     * {@code after}, past {@code at}.
     */
    private static Option<Integer> lastBreak(String text, int at, int fits, IntPredicate after) {
        return Iterator.rangeBy(fits, at, -1).find(k -> after.test(text.charAt(k - 1)));
    }

    /**
     * The index of the first character of {@code text} from {@code from} on that is no space; its length when there is
     * none.
     */
    private static int spacesFrom(String text, int from) {
        return Iterator.range(from, text.length())
                .find(at -> !Character.isWhitespace(text.charAt(at)))
                .getOrElse(text.length());
    }

    /**
     * Whether the characters of {@code text} from {@code from} up to {@code until} are more than spaces: the
     * indentation of a line is no word to break after.
     */
    private static boolean hasWord(String text, int from, int until) {
        return Iterator.range(from, until).exists(at -> !Character.isWhitespace(text.charAt(at)));
    }
}
