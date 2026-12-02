package net.vanfleteren.jazygit.kernel.content.diff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.style.Color;
import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.vavr.collection.List;
import io.vavr.collection.Vector;
import io.vavr.control.Option;
import java.util.stream.Collectors;
import net.vanfleteren.jazygit.core.git.model.ParsedDiff;
import net.vanfleteren.jazygit.core.repo.RepoPath;
import net.vanfleteren.jazygit.kernel.content.SearchHits;
import net.vanfleteren.jazygit.kernel.state.diff.Anchor;
import net.vanfleteren.jazygit.kernel.state.diff.DiffSide;
import net.vanfleteren.jazygit.kernel.state.diff.Expansion;
import net.vanfleteren.jazygit.kernel.ui.content.Drawn;
import net.vanfleteren.jazygit.kernel.ui.text.Rows;
import net.vanfleteren.jazygit.kernel.ui.theme.Theme;
import org.junit.jupiter.api.Test;

/**
 * The unified rich view with its long lines wrapped on words (ADR 223).
 */
class WrappedDiffTest {

    private static final ParsedDiff DIFF = ParsedDiff.of("""
            diff --git a/a.txt b/a.txt
            --- a/a.txt
            +++ b/a.txt
            @@ -1,2 +1,2 @@
             the quick brown fox jumps over the lazy dog
            -short
            +one two three four five six seven eight
            """);

    private static final RepoPath PATH = new RepoPath("a.txt");

    private static final Style ADDED = Style.EMPTY.bg(Color.GREEN);

    private static final Theme.SpanStyles STYLES =
            cssClass -> cssClass.equals(Theme.Classes.DIFF_ADDED_LINE) ? ADDED : Style.EMPTY;

    @Test
    void aLineWiderThanTheAreaGoesOnInRowsThatStartWithAnArrow() {
        Drawn drawn = drawn(30, true);

        assertEquals(
                List.of(
                        " modified  a.txt",
                        "1 1 │   the quick brown fox",
                        "    │ ↪ jumps over the lazy",
                        "    │ ↪ dog",
                        "2   │ - short",
                        "  2 │ + one two three four",
                        "    │ ↪ five six seven eight",
                        "┄┄┄ │ more ┄"),
                text(drawn.lines()).map(String::stripTrailing));
        // Nothing is wider than the area, so it does not scroll sideways.
        assertEquals(30, drawn.widest().getAsInt());
    }

    @Test
    void aLineWrappedIsOneStopOfAllItsRows() {
        Drawn drawn = drawn(30, true);

        assertEquals(
                List.of(3, 1, 2),
                drawn.stops()
                        .filter(stop -> stop.mark().anchor() instanceof Anchor.OnLine)
                        .map(stop -> stop.mark().lines()));
        assertEquals(
                List.of(1, 4, 5),
                drawn.stops()
                        .filter(stop -> stop.mark().anchor() instanceof Anchor.OnLine)
                        .map(Drawn.Stop::row));
    }

    @Test
    void eachRowOfAChangedLineIsTintedAsWideAsTheArea() {
        List<Line> added = drawn(30, true).lines().drop(5).take(2);

        assertEquals(List.of(30, 30), added.map(Line::width));
        assertEquals(
                List.of(ADDED, ADDED), added.map(line -> line.spans().getLast().style()));
    }

    @Test
    void longLinesAreCutOffWhenTheyAreNotWrapped() {
        Drawn drawn = drawn(30, false);

        assertEquals(5, drawn.lines().size());
        assertTrue(drawn.widest().getAsInt() > 30);
    }

    @Test
    void anAreaTooNarrowForTwentyColumnsOfCodeDoesNotWrap() {
        // A gutter of 6 and a marker of 2 leave 19 columns.
        assertEquals(5, drawn(27, true).lines().size());
        assertEquals(8, drawn(28, true).lines().size());
    }

    @Test
    void aMatchAcrossTheRowsOfALineIsFoundAndTintedInEach() {
        Rows rows = drawn(30, true).rows();
        Style match = Style.EMPTY.bg(Color.YELLOW);

        SearchHits hits = SearchHits.of(rows, "fox jumps");
        Rows tinted = hits.tinted(rows, 0, rows.size(), Option.none(), match, match);

        assertEquals(List.of(new SearchHits.Hit(1, 16)), hits.hits().toList());
        assertEquals(List.of("fox ", "jumps"), List.of(1, 2).map(row -> tintedText(tinted.get(row), match)));
    }

    @Test
    void theCursorTintsEachRowOfItsLine() {
        Drawn drawn = drawn(30, true);
        Style tint = Style.EMPTY.bg(Color.BLUE);
        DiffCursor cursor = DiffCursor.of(
                        drawn.stops().toVector(),
                        0,
                        drawn.lines().size(),
                        10,
                        0,
                        Option.some(new Anchor.OnLine(PATH, DiffSide.NEW, 2)),
                        Option.none())
                .get();

        Rows tinted = cursor.tinted(drawn.rows(), tint);

        assertEquals(
                List.of(false, false, false, false, false, true, true, false),
                Vector.range(0, tinted.size())
                        .map(row ->
                                tinted.get(row).spans().getLast().style().bg().equals(tint.bg()))
                        .toList());
    }

    private static Drawn drawn(int width, boolean wrapped) {
        return RichDiff.drawn(
                Expansion.Folded.of(DIFF),
                Option.none(),
                Option.none(),
                RichDiff.Drawing.of(STYLES).withWidth(width).withWrapped(wrapped));
    }

    /**
     * The text of the spans of {@code line} in {@code style}.
     */
    private static String tintedText(Line line, Style style) {
        return line.spans().stream()
                .filter(span -> span.style().bg().equals(style.bg()))
                .map(Span::content)
                .collect(Collectors.joining());
    }

    private static List<String> text(List<Line> lines) {
        return lines.map(line -> line.spans().stream().map(Span::content).collect(Collectors.joining()));
    }
}
