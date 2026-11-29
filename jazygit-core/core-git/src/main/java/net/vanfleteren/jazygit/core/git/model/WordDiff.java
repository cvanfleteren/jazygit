package net.vanfleteren.jazygit.core.git.model;

import io.vavr.Tuple;
import io.vavr.Tuple2;
import io.vavr.collection.BitSet;
import io.vavr.collection.List;
import io.vavr.collection.Vector;
import io.vavr.control.Option;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import net.vanfleteren.jazygit.core.git.model.UnifiedDiff.DiffLine;

/**
 * Which words of a changed line changed. In each block of removed lines followed by added lines, the first removed
 * line is paired with the first added one, and so on; a pair is compared word by word. What git notes in a block,
 * like {@code \ No newline at end of file}, does not end it.
 */
public final class WordDiff {

    // What a character of a line is part of: a word, a run of whitespace, or neither, when it is a token by itself.
    static final int WORD = 0;
    static final int SPACE = 1;
    static final int OTHER = 2;
    // The join controls, which Unicode counts as word characters, and the one whitespace below U+00A0 outside 9-13.
    private static final int ZERO_WIDTH_NON_JOINER = 0x200C;
    private static final int ZERO_WIDTH_JOINER = 0x200D;
    private static final int NEXT_LINE = 0x85;
    // Below this share of the characters of a pair kept, the line was rewritten, and nothing is highlighted.
    private static final double MIN_KEPT = 0.5;
    // Longer pairs are not compared, whatever is left of the budget.
    private static final int MAX_CELLS = 250_000;

    private WordDiff() {}

    /**
     * The words of each line of each of {@code hunks}, the hunks of a diff in order, which share {@code budget}: it is
     * spent on them in that order, as {@link #hunk} tells for one.
     */
    public static List<List<LineWords>> hunks(List<List<DiffLine>> hunks, Budget budget) {
        return hunks.foldLeft(Tuple.of(List.<List<LineWords>>empty(), budget), (done, lines) -> {
                    HunkWords words = hunk(lines, done._2);
                    return Tuple.of(done._1.prepend(words.lines()), words.left());
                })
                ._1
                .reverse();
    }

    /**
     * The words of each line of {@code lines}, a hunk, with {@code budget} left of the cells the hunks of a diff share,
     * and what is left of it for the hunks after this one: one unchanged segment for a line that is not part of a
     * pair, or whose pair changed too much or was not compared as the budget was spent; else the parts it shares with
     * its pair, and those it does not.
     */
    static HunkWords hunk(List<DiffLine> lines, Budget budget) {
        Vector<DiffLine> indexed = lines.toVector();
        // Unfolded rather than recursive, as a hunk can be longer than the stack is deep.
        List<Block> blocks = List.unfoldRight(
                Tuple.of(0, budget.cells()),
                at -> Option.when(at._1 < indexed.size(), () -> {
                    Block block = block(indexed, at._1, at._2);
                    return Tuple.of(block, Tuple.of(block.next(), block.left()));
                }));
        return new HunkWords(
                blocks.flatMap(Block::segments).map(LineWords::new),
                blocks.lastOption().map(block -> new Budget(block.left())).getOrElse(budget));
    }

    /**
     * The block that starts at line {@code at}: removed lines and the added lines after them, or else the one line
     * there, with {@code budget} cells to fill.
     */
    private static Block block(Vector<DiffLine> lines, int at, long budget) {
        if (lines.get(at).kind() != DiffLine.Kind.REMOVED) {
            return new Block(List.of(whole(lines.get(at).text())), at + 1, budget);
        }
        Vector<DiffLine> removedRun = run(lines, at, DiffLine.Kind.REMOVED);
        Vector<DiffLine> addedRun = run(lines, at + removedRun.size(), DiffLine.Kind.ADDED);
        Vector<DiffLine> removed = removedRun.filter(line -> line.kind() == DiffLine.Kind.REMOVED);
        Vector<DiffLine> added = addedRun.filter(line -> line.kind() == DiffLine.Kind.ADDED);
        Tuple2<List<Compared>, Long> pairs = removed.zip(added)
                .foldLeft(Tuple.of(List.<Compared>empty(), budget), (done, pair) -> {
                    Spent compared = compared(pair._1.text(), pair._2.text(), done._2);
                    return Tuple.of(done._1.prepend(compared.pair()), compared.left());
                })
                .map1(List::reverse);
        List<List<Segment>> removedSegments = pairs._1
                .map(Compared::removed)
                .appendAll(removed.drop(pairs._1.size()).map(line -> whole(line.text())));
        List<List<Segment>> addedSegments = pairs._1
                .map(Compared::added)
                .appendAll(added.drop(pairs._1.size()).map(line -> whole(line.text())));
        return new Block(
                placed(removedRun, DiffLine.Kind.REMOVED, removedSegments)
                        .appendAll(placed(addedRun, DiffLine.Kind.ADDED, addedSegments)),
                at + removedRun.size() + addedRun.size(),
                pairs._2);
    }

    /**
     * The lines from {@code at} on that are of {@code kind}, with the notes among them.
     */
    private static Vector<DiffLine> run(Vector<DiffLine> lines, int at, DiffLine.Kind kind) {
        return lines.drop(at).takeWhile(line -> line.kind() == kind || line.kind() == DiffLine.Kind.NOTE);
    }

    /**
     * The segments of the lines of {@code run}: those of {@code kind} take {@code segments} in order, the notes are
     * whole.
     */
    private static List<List<Segment>> placed(Vector<DiffLine> run, DiffLine.Kind kind, List<List<Segment>> segments) {
        return run.foldLeft(
                        Tuple.of(List.<List<Segment>>empty(), segments),
                        (done, line) -> line.kind() == kind
                                ? Tuple.of(done._1.prepend(done._2.head()), done._2.tail())
                                : Tuple.of(done._1.prepend(whole(line.text())), done._2))
                ._1
                .reverse();
    }

    /**
     * The segments of {@code removed} and of {@code added}, each compared with the other.
     */
    static Compared compared(String removed, String added) {
        return compared(removed, added, Budget.FULL.cells()).pair();
    }

    /**
     * Like {@link #compared(String, String)}, with {@code budget} cells to fill, and what is left of it. A pair that
     * would fill more is not compared.
     */
    private static Spent compared(String removed, String added, long budget) {
        int total = removed.length() + added.length();
        // A pair that differs in an insertion or a deletion only keeps all of its shorter line, and what is between the
        // tokens both start and end with in the longer one is its one change. Those tokens are found on the characters,
        // so such a pair, like a line indented, is not even split into tokens.
        int start = sharedStart(removed, added);
        int end = sharedEnd(removed, added, start);
        if (start + end == Math.min(removed.length(), added.length())) {
            return new Spent(
                    rewritten(Math.min(removed.length(), added.length()), total)
                            ? new Compared(whole(removed), whole(added))
                            : new Compared(around(removed, start, end), around(added, start, end)),
                    budget);
        }
        String[] before = tokens(removed);
        String[] after = tokens(added);
        // The tokens both start and end with are kept as they are; only those between them are compared, which for a
        // line changed in a word or two leaves next to nothing.
        int prefix = commonPrefix(before, after);
        int suffix = commonSuffix(before, after, prefix);
        long cells = (long) (before.length - prefix - suffix) * (after.length - prefix - suffix);
        // A pair that could not keep enough even if its tokens were in the same order was rewritten: it is drawn whole
        // without filling the table, and leaves the budget to the pairs after it. Counting its tokens is not worth it
        // for a table of no more cells than it has tokens to count.
        int between = before.length + after.length - 2 * (prefix + suffix);
        if (cells > MAX_CELLS
                || cells > budget
                || (cells > between && rewritten(mostKept(before, after, prefix, suffix), total))) {
            return new Spent(new Compared(whole(removed), whole(added)), budget);
        }
        Kept kept = kept(before, after, prefix, suffix);
        int keptChars = IntStream.range(0, before.length)
                .filter(kept.before()::contains)
                .map(i -> before[i].length())
                .sum();
        return new Spent(
                rewritten(keptChars, total)
                        ? new Compared(whole(removed), whole(added))
                        : new Compared(joined(before, kept.before()), joined(after, kept.after())),
                budget - cells);
    }

    /**
     * Whether a pair of {@code total} characters, of which {@code keptChars} of each line are kept, was rewritten.
     */
    private static boolean rewritten(int keptChars, int total) {
        return total == 0 || 2.0 * keptChars / total < MIN_KEPT;
    }

    /**
     * The most characters of {@code before} its longest common subsequence with {@code after} can keep: those of
     * the first {@code prefix} and the last {@code suffix} tokens, and of each token between them as often as both
     * have it there, whatever their order. Counting them takes no table.
     */
    private static int mostKept(String[] before, String[] after, int prefix, int suffix) {
        // Counted in a map filled in place, as it runs for most pairs that are compared.
        Map<String, int[]> inAfter = new HashMap<>();
        for (int j = prefix; j < after.length - suffix; j++) {
            inAfter.computeIfAbsent(after[j], token -> new int[1])[0]++;
        }
        int kept = IntStream.concat(IntStream.range(0, prefix), IntStream.range(before.length - suffix, before.length))
                .map(i -> before[i].length())
                .sum();
        for (int i = prefix; i < before.length - suffix; i++) {
            int[] left = inAfter.get(before[i]);
            if (left != null && left[0] > 0) {
                left[0]--;
                kept += before[i].length();
            }
        }
        return kept;
    }

    /**
     * How many tokens {@code before} and {@code after} start with alike.
     */
    private static int commonPrefix(String[] before, String[] after) {
        int shorter = Math.min(before.length, after.length);
        return IntStream.range(0, shorter)
                .filter(i -> !before[i].equals(after[i]))
                .findFirst()
                .orElse(shorter);
    }

    /**
     * How many tokens {@code before} and {@code after} end with alike, of those after the first {@code prefix}.
     */
    private static int commonSuffix(String[] before, String[] after, int prefix) {
        int shorter = Math.min(before.length, after.length) - prefix;
        return IntStream.range(0, shorter)
                .filter(i -> !before[before.length - 1 - i].equals(after[after.length - 1 - i]))
                .findFirst()
                .orElse(shorter);
    }

    /**
     * Which of the tokens of {@code before} and of {@code after} are in their longest common subsequence: the first
     * {@code prefix} and the last {@code suffix}, which they share, and those of the longest common subsequence of the
     * tokens between them.
     */
    private static Kept kept(String[] before, String[] after, int prefix, int suffix) {
        int n = before.length - suffix;
        int m = after.length - suffix;
        boolean[] keptBefore = new boolean[before.length];
        boolean[] keptAfter = new boolean[after.length];
        Arrays.fill(keptBefore, 0, prefix, true);
        Arrays.fill(keptAfter, 0, prefix, true);
        Arrays.fill(keptBefore, n, before.length, true);
        Arrays.fill(keptAfter, m, after.length, true);
        // The classic table, filled in place, on arrays as it is the hot loop: lengths[i][j] is the longest common
        // subsequence of the tokens from prefix + i and from prefix + j on, up to the suffix.
        int[][] lengths = new int[n - prefix + 1][m - prefix + 1];
        for (int i = n - prefix - 1; i >= 0; i--) {
            for (int j = m - prefix - 1; j >= 0; j--) {
                lengths[i][j] = before[prefix + i].equals(after[prefix + j])
                        ? lengths[i + 1][j + 1] + 1
                        : Math.max(lengths[i + 1][j], lengths[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        while (prefix + i < n && prefix + j < m) {
            if (before[prefix + i].equals(after[prefix + j])) {
                keptBefore[prefix + i++] = true;
                keptAfter[prefix + j++] = true;
            } else if (lengths[i + 1][j] >= lengths[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }
        return new Kept(indices(keptBefore), indices(keptAfter));
    }

    /**
     * The indices of {@code flags} that are set.
     */
    private static BitSet<Integer> indices(boolean[] flags) {
        return BitSet.ofAll(
                IntStream.range(0, flags.length).filter(i -> flags[i]).toArray());
    }

    /**
     * The words, runs of whitespace and single other characters of {@code line}, scanned by hand rather than matched
     * with a pattern, as every changed line is split.
     */
    static String[] tokens(String line) {
        java.util.List<String> tokens = new ArrayList<>();
        int start = 0;
        while (start < line.length()) {
            int kind = kind(line.codePointAt(start));
            int end = start + Character.charCount(line.codePointAt(start));
            while (kind != OTHER && end < line.length() && kind(line.codePointAt(end)) == kind) {
                end += Character.charCount(line.codePointAt(end));
            }
            tokens.add(line.substring(start, end));
            start = end;
        }
        return tokens.toArray(String[]::new);
    }

    /**
     * Whether {@code codePoint} is part of a word, of whitespace, or neither, as {@code \w} and {@code \s} have it
     * with {@link java.util.regex.Pattern#UNICODE_CHARACTER_CLASS}: a word is the Unicode Alphabetic property, a
     * digit, a mark, connector punctuation or a join control; whitespace is the Unicode White_Space property.
     */
    static int kind(int codePoint) {
        if (Character.isAlphabetic(codePoint)
                || Character.isDigit(codePoint)
                || codePoint == ZERO_WIDTH_NON_JOINER
                || codePoint == ZERO_WIDTH_JOINER) {
            return WORD;
        }
        if (Character.isSpaceChar(codePoint) || (codePoint >= '\t' && codePoint <= '\r') || codePoint == NEXT_LINE) {
            return SPACE;
        }
        return switch (Character.getType(codePoint)) {
            case Character.CONNECTOR_PUNCTUATION,
                    Character.NON_SPACING_MARK,
                    Character.ENCLOSING_MARK,
                    Character.COMBINING_SPACING_MARK -> WORD;
            default -> OTHER;
        };
    }

    /**
     * The {@code tokens}, the ones not {@code kept} changed, with neighbours that are alike joined. Whitespace kept
     * between two changed tokens is changed too, so that changed words with only whitespace between them are one
     * segment rather than one each.
     */
    private static List<Segment> joined(String[] tokens, BitSet<Integer> kept) {
        // A run of whitespace is one token, so whitespace between two changed tokens is a single token.
        IntPredicate unchanged = i -> kept.contains(i) && !spaceBetweenChanges(tokens, kept, i);
        // Where each run of alike tokens starts; each run is joined at once, as joining it a token at a time copies
        // it once for every token.
        int[] starts = IntStream.rangeClosed(0, tokens.length)
                .filter(i -> i == 0 || i == tokens.length || unchanged.test(i) != unchanged.test(i - 1))
                .toArray();
        return List.range(0, starts.length - 1)
                .map(run -> Tuple.of(starts[run], starts[run + 1]))
                .map(run -> new Segment(
                        String.join("", Arrays.asList(tokens).subList(run._1, run._2)), !unchanged.test(run._1)));
    }

    /**
     * Whether token {@code i} is whitespace with a changed token on either side of it.
     */
    private static boolean spaceBetweenChanges(String[] tokens, BitSet<Integer> kept, int i) {
        boolean inside = i > 0 && i < tokens.length - 1;
        return inside && !kept.contains(i - 1) && !kept.contains(i + 1) && kind(tokens[i].codePointAt(0)) == SPACE;
    }

    /**
     * How many characters the tokens {@code removed} and {@code added} start with alike have: the characters they
     * start with alike, up to where a token starts in both. A token starts where it does whatever comes after it, so
     * the tokens before there are those of {@link #commonPrefix}.
     */
    private static int sharedStart(String removed, String added) {
        int shorter = Math.min(removed.length(), added.length());
        int alike = IntStream.range(0, shorter)
                .filter(i -> removed.charAt(i) != added.charAt(i))
                .findFirst()
                .orElse(shorter);
        // Ends, as a token starts at 0.
        return IntStream.iterate(alike, at -> at - 1)
                .filter(at -> splits(removed, at) && splits(added, at))
                .findFirst()
                .getAsInt();
    }

    /**
     * How many characters the tokens {@code removed} and {@code added} end with alike have, of those after the first
     * {@code start}: as {@link #sharedStart}, from the end, and those of {@link #commonSuffix}.
     */
    private static int sharedEnd(String removed, String added, int start) {
        int shorter = Math.min(removed.length(), added.length()) - start;
        int alike = IntStream.range(0, shorter)
                .filter(i -> removed.charAt(removed.length() - 1 - i) != added.charAt(added.length() - 1 - i))
                .findFirst()
                .orElse(shorter);
        // Ends, as a token ends at the end of a line.
        return IntStream.iterate(alike, from -> from - 1)
                .filter(from -> splits(removed, removed.length() - from) && splits(added, added.length() - from))
                .findFirst()
                .getAsInt();
    }

    /**
     * Whether a token of {@code line} starts or ends at {@code at}, as {@link #tokens} splits it: at either end, and
     * between two code points unless they are of a word, or of whitespace, both.
     */
    private static boolean splits(String line, int at) {
        if (at == 0 || at == line.length()) {
            return true;
        }
        if (Character.isHighSurrogate(line.charAt(at - 1)) && Character.isLowSurrogate(line.charAt(at))) {
            return false;
        }
        int before = kind(line.codePointBefore(at));
        return before == OTHER || before != kind(line.codePointAt(at));
    }

    /**
     * The segments of {@code line}: the first {@code start} and the last {@code end} characters unchanged, and those
     * between them, if any, changed.
     */
    private static List<Segment> around(String line, int start, int end) {
        if (start + end == line.length()) {
            return whole(line);
        }
        return List.of(
                        new Segment(line.substring(0, start), false),
                        new Segment(line.substring(start, line.length() - end), true),
                        new Segment(line.substring(line.length() - end), false))
                .filter(segment -> !segment.text().isEmpty());
    }

    private static List<Segment> whole(String text) {
        return List.of(new Segment(text, false));
    }

    /**
     * How many cells the comparisons of a whole diff may fill: each pair fills the product of the counts of its words,
     * leaving out those it starts and ends with alike; a pair that could not keep enough to be highlighted, whatever
     * the order of its words, fills none.
     *
     * @param cells how many are left to fill
     */
    public record Budget(long cells) {

        /**
         * The budget of a whole diff. The comparisons run where the diff is drawn, so a diff of many long lines must
         * not hold that up; once this is spent, the lines left are drawn whole, but for a pair that differs in an
         * insertion or a deletion only, which fills no cells.
         */
        public static final Budget FULL = new Budget(2_000_000);
    }

    /**
     * The words of the lines of a hunk, in the order it has them, and what is left of the budget for the hunks after
     * it.
     */
    public record HunkWords(List<LineWords> lines, Budget left) {}

    /**
     * The words of a line: its segments, in order, which together are its text.
     */
    public record LineWords(List<Segment> segments) {}

    /**
     * A part of a line.
     *
     * @param changed whether it is not in the line it was compared with, or is whitespace between two parts that are
     *     not
     */
    public record Segment(String text, boolean changed) {}

    /**
     * The segments of the lines of a block, the line after it, and what is left of the budget.
     */
    private record Block(List<List<Segment>> segments, int next, long left) {}

    /**
     * The segments of a removed line and of the added line it pairs with, each compared with the other.
     */
    record Compared(List<Segment> removed, List<Segment> added) {}

    /**
     * A pair compared, and what is left of the budget after it.
     */
    private record Spent(Compared pair, long left) {}

    /**
     * Which tokens of a removed line, and of the added line it pairs with, are kept, by their index.
     */
    private record Kept(BitSet<Integer> before, BitSet<Integer> after) {}
}
