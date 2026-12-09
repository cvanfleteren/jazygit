package net.vanfleteren.jazygit.kernel.content.diff;

import static org.junit.jupiter.api.Assertions.*;

import dev.tamboui.style.Modifier;
import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.vavr.collection.List;
import io.vavr.collection.Vector;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RepoPath;
import net.vanfleteren.jazygit.kernel.content.TextWindow;
import net.vanfleteren.jazygit.kernel.state.diff.Anchor;
import net.vanfleteren.jazygit.kernel.state.diff.DiffSide;
import net.vanfleteren.jazygit.kernel.state.diff.DiffStops;
import net.vanfleteren.jazygit.kernel.state.diff.Remark;
import net.vanfleteren.jazygit.kernel.state.diff.RemarkThread;
import net.vanfleteren.jazygit.kernel.toolkit.text.Rows;
import net.vanfleteren.jazygit.kernel.ui.content.Drawn;
import net.vanfleteren.jazygit.kernel.ui.content.Halves;
import org.junit.jupiter.api.Test;

/**
 * How the keys and the wheel move the cursor of a rich diff and scroll its view (ADR 60).
 */
class DiffCursorTest {

    private static final Anchor LEAD = new Anchor.Lead();
    private static final Anchor FILE = new Anchor.File(new RepoPath("a.txt"));
    private static final Anchor ONE = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 1);
    private static final Anchor THREAD = new Anchor.Thread(
            new RemarkThread.Id("T"), Option.of(new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 1)));
    private static final Anchor TWO = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 2);
    private static final Anchor THREE = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 3);

    // 20 lines shown 5 at a time: a lead of 3 lines, a bar, line 1, a thread of 10 lines, line 2, and line 3 with the
    // 3 lines after it that are no stop.
    private static final Vector<Drawn.Stop> STOPS = Vector.of(
            stop(LEAD, 3, 0), stop(FILE, 1, 3), line(ONE, 4), stop(THREAD, 10, 5), line(TWO, 15), line(THREE, 16));

    private static final Anchor FIRST = new Anchor.Thread(
            new RemarkThread.Id("T1"), Option.of(new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 1)));
    private static final Anchor LAST = new Anchor.Thread(
            new RemarkThread.Id("T2"), Option.of(new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 2)));

    // A bar, line 1 and its thread, line 2 and its thread, and line 3: 6 lines, all on one screen.
    private static final Vector<Drawn.Stop> TWO_THREADS = Vector.of(
            stop(FILE, 1, 0), line(ONE, 1), stop(FIRST, 1, 2), line(TWO, 3), stop(LAST, 1, 4), line(THREE, 5));

    private static Drawn.Stop stop(Anchor anchor, int lines, int row) {
        return new Drawn.Stop(new Drawn.Mark(anchor, lines, 8, Option.none()), row);
    }

    private static Drawn.Stop line(Anchor anchor, int row) {
        return new Drawn.Stop(new Drawn.Mark(anchor, 1, 8, Option.of(new DiffStops.HunkAt(0, 0))), row);
    }

    /**
     * The cursor of a diff of {@code lines} lines with {@code stops}, looked for from the first stop.
     */
    private static Option<DiffCursor> cursor(
            Vector<Drawn.Stop> stops, int lines, int height, int row, Option<Anchor> at, Option<Anchor> mark) {
        return DiffCursor.of(stops, 0, lines, height, row, at, mark);
    }

    private static DiffCursor on(Anchor anchor, int row) {
        return cursor(STOPS, 20, 5, row, Option.of(anchor), Option.none()).get();
    }

    private static void assertAt(Anchor anchor, int row, DiffCursor cursor) {
        assertEquals(anchor, cursor.anchor());
        assertEquals(row, cursor.row());
    }

    @Test
    void itStartsOnTheFirstStopAndADiffWithoutStopsHasNone() {
        assertAt(LEAD, 0, cursor(STOPS, 20, 5, 0, Option.none(), Option.none()).get());
        assertEquals(Option.none(), cursor(Vector.empty(), 20, 5, 0, Option.none(), Option.none()));
    }

    @Test
    void theViewIsScrolledToShowTheStopOfTheCursor() {
        assertAt(TWO, 11, on(TWO, 0));
        assertAt(ONE, 4, on(ONE, 15));
    }

    @Test
    void aMatchOfASearchTakesTheCursorToItsStopAndTheViewToItsLine() {
        // As much of the thread as fits, then on to the line of the match in it.
        assertAt(THREAD, 8, on(LEAD, 0).toLine(12).get());
        assertAt(THREE, 15, on(LEAD, 0).toLine(16).get());
        assertEquals(16, on(LEAD, 0).toLine(16).get().stopStart());
    }

    @Test
    void whileARangeIsOpenAMatchOnlyReachesItToALineOfItsHunk() {
        DiffCursor ranged =
                cursor(STOPS, 20, 5, 0, Option.of(ONE), Option.of(ONE)).get();

        assertEquals(Option.none(), ranged.toLine(12));
        DiffCursor reached = ranged.toLine(15).get();
        assertEquals(TWO, reached.anchor());
        assertEquals(Option.of(ONE), reached.markAnchor());
    }

    @Test
    void downMovesFromStopToStopAndTheViewFollows() {
        DiffCursor cursor = on(LEAD, 0).down();
        assertAt(FILE, 0, cursor);
        cursor = cursor.down();
        assertAt(ONE, 0, cursor);
    }

    @Test
    void aStopHigherThanTheViewIsScrolledThroughBeforeTheNextOne() {
        DiffCursor thread = on(ONE, 0).down();
        // As much of the thread as fits, from its first line.
        assertAt(THREAD, 5, thread);

        DiffCursor through = thread.down().down().down().down().down();
        assertAt(THREAD, 10, through);

        assertAt(TWO, 11, through.down());
    }

    @Test
    void upScrollsThroughTheLinesOfItsStopAboveTheScreenFirst() {
        DiffCursor thread = on(TWO, 11).up();
        // As much of the thread as fits, to its last line.
        assertAt(THREAD, 10, thread);

        DiffCursor top = thread.up().up().up().up().up();
        assertAt(THREAD, 5, top);
        assertAt(ONE, 4, top.up());
    }

    @Test
    void theLeadIsScrolledThroughToTheTop() {
        DiffCursor lead = on(FILE, 3).up();
        assertAt(LEAD, 0, lead);
        assertAt(LEAD, 0, lead.up());
    }

    @Test
    void theLastStopScrollsToTheEndOfTheDiff() {
        DiffCursor last = on(THREE, 11);
        assertAt(THREE, 15, last.down().down().down().down().down());
    }

    @Test
    void homeAndEndGoToTheFirstAndTheLastStop() {
        assertAt(LEAD, 0, on(TWO, 11).home());
        assertAt(THREE, 15, on(LEAD, 0).end());
    }

    @Test
    void aScrollThatWouldLeaveTheCursorOffTheScreenPullsItAlong() {
        assertAt(THREAD, 6, on(ONE, 4).scrolled(2));
        assertAt(THREAD, 8, on(TWO, 11).scrolled(-3));
        // While it has a line on the screen, it stays.
        assertAt(THREAD, 7, on(THREAD, 5).scrolled(2));
    }

    @Test
    void pagesMoveTheViewAndPullTheCursorToTheFirstOrLastStopOnTheScreen() {
        assertAt(FILE, 3, on(LEAD, 0).scrolled(3));
        assertAt(THREAD, 5, on(LEAD, 0).pageDown());
        assertAt(THREAD, 10, on(THREE, 15).pageUp());
    }

    @Test
    void aRangeStartsOnALineAndMovesOverTheLinesOfItsHunkOnly() {
        assertEquals(Option.none(), on(FILE, 0).marked());
        DiffCursor range = on(TWO, 11).marked().get();
        assertEquals(Option.of(TWO), range.markAnchor());

        assertAt(THREE, 15, range.down());
        assertEquals(THREE, range.down().down().anchor());
        // Over the thread between two lines, and no further than the first line of the hunk.
        assertAt(ONE, 4, range.up());
        assertEquals(ONE, range.up().up().anchor());
        assertEquals(Option.none(), range.nextThread());
        assertEquals(TWO, range.home().anchor());

        assertEquals(Option.none(), range.marked().get().markAnchor());
    }

    @Test
    void theNextAndThePreviousThread() {
        assertAt(THREAD, 5, on(LEAD, 0).nextThread().get());
        assertAt(THREAD, 10, on(THREE, 15).previousThread().get());
        // Around the end, and the start; the view stays where the thread is shown already.
        assertAt(THREAD, 11, on(TWO, 11).nextThread().get());
        assertAt(THREAD, 5, on(LEAD, 0).previousThread().get());
        // The only thread is no other.
        assertEquals(Option.none(), on(THREAD, 5).nextThread());
        assertEquals(Option.none(), on(THREAD, 5).previousThread());
    }

    @Test
    void theNextAndThePreviousThreadGoAroundInTheirOwnDirection() {
        assertEquals(FIRST, onTwoThreads(THREE).nextThread().get().anchor());
        assertEquals(LAST, onTwoThreads(FILE).previousThread().get().anchor());
        assertEquals(LAST, onTwoThreads(TWO).nextThread().get().anchor());
        assertEquals(FIRST, onTwoThreads(TWO).previousThread().get().anchor());
    }

    @Test
    void aCommentIsAStopThatTheNextAndThePreviousThreadGoFrom() {
        Anchor reply = new Anchor.Remark(new Remark.Id("R"), (Anchor.Thread) FIRST);
        Vector<Drawn.Stop> stops = Vector.of(
                stop(FILE, 1, 0),
                line(ONE, 1),
                stop(FIRST, 1, 2),
                stop(reply, 1, 3),
                line(TWO, 4),
                stop(LAST, 1, 5),
                line(THREE, 6));
        DiffCursor onReply =
                cursor(stops, 7, 20, 0, Option.of(reply), Option.none()).get();

        // n and N go from thread to thread, not from comment to comment (ADR 62).
        assertEquals(LAST, onReply.nextThread().get().anchor());
        assertEquals(FIRST, onReply.previousThread().get().anchor());
        assertEquals(reply, onReply.up().down().anchor());
        assertEquals(TWO, onReply.down().anchor());
        assertEquals(FIRST, onReply.up().anchor());
    }

    private static DiffCursor onTwoThreads(Anchor anchor) {
        return cursor(TWO_THREADS, 6, 20, 0, Option.of(anchor), Option.none()).get();
    }

    @Test
    void aClickPutsTheCursorOnTheStopOfTheLineClickedAndLeavesTheView() {
        // The view from line 3 shows the bar, line 1 and the first 3 lines of the thread.
        assertAt(FILE, 3, on(FILE, 3).clicked(0).get());
        assertAt(ONE, 3, on(FILE, 3).clicked(1).get());
        assertAt(THREAD, 3, on(FILE, 3).clicked(4).get());
        // The 3 lines after line 3 are its.
        assertAt(THREE, 15, on(TWO, 15).clicked(4).get());

        assertEquals(Option.none(), on(FILE, 3).clicked(-1));
        assertEquals(Option.none(), on(FILE, 3).clicked(5));
    }

    @Test
    void whileARangeIsOpenAClickReachesItOnlyToALineOfItsHunk() {
        // The view from line 12 shows the end of the thread, line 2 and line 3.
        DiffCursor range = on(TWO, 12).marked().get();

        assertEquals(Option.none(), range.clicked(0));
        DiffCursor reached = range.clicked(4).get();
        assertEquals(THREE, reached.anchor());
        assertEquals(Option.of(TWO), reached.markAnchor());
    }

    @Test
    void theCursorOnAnAnchorThatIsTwiceIsOnTheOneNearestWhereItWas() {
        Vector<Drawn.Stop> stops = Vector.of(stop(FILE, 1, 0), line(ONE, 1), line(FILE, 2));

        assertEquals(
                2,
                DiffCursor.of(stops, 2, 3, 5, 0, Option.of(FILE), Option.none())
                        .get()
                        .stop());
        assertEquals(
                0,
                DiffCursor.of(stops, 0, 3, 5, 0, Option.of(FILE), Option.none())
                        .get()
                        .stop());
    }

    @Test
    void aMarkThatIsInTwoHunksIsTheOneInTheHunkOfTheCursor() {
        // Line 1 of the first hunk, and line 1 again in a second hunk far from it, as the cursor is.
        Drawn.Stop other = new Drawn.Stop(new Drawn.Mark(ONE, 1, 8, Option.of(new DiffStops.HunkAt(0, 1))), 2);
        Drawn.Stop cursorOn = new Drawn.Stop(new Drawn.Mark(TWO, 1, 8, Option.of(new DiffStops.HunkAt(0, 1))), 3);
        Vector<Drawn.Stop> stops = Vector.of(line(ONE, 0), stop(FILE, 1, 1), other, cursorOn);

        DiffCursor cursor =
                DiffCursor.of(stops, 0, 4, 5, 0, Option.of(TWO), Option.of(ONE)).get();

        assertEquals(Option.of(2), cursor.mark());
    }

    @Test
    void aMarkThatIsNotALineOfTheHunkOfTheCursorIsDropped() {
        assertEquals(
                Option.none(),
                cursor(STOPS, 20, 5, 0, Option.of(TWO), Option.of(FILE)).get().markAnchor());
        assertEquals(
                Option.of(ONE),
                cursor(STOPS, 20, 5, 0, Option.of(TWO), Option.of(ONE)).get().markAnchor());
    }

    @Test
    void theStopOfAnAnchorIsTheOneWithItClosestToWhereItIsLookedForFrom() {
        Vector<Drawn.Stop> stops = Vector.of(stop(FILE, 1, 0), line(ONE, 1), line(TWO, 2), line(FILE, 3));

        assertEquals(Option.of(0), DiffCursor.index(stops, FILE, 0));
        assertEquals(Option.of(3), DiffCursor.index(stops, FILE, 2));
        assertEquals(Option.of(1), DiffCursor.index(stops, ONE, 3));
        // As far before as after, the one before.
        assertEquals(Option.of(1), DiffCursor.index(stops, ONE, 99));
        assertEquals(Option.of(0), DiffCursor.index(Vector.of(stop(FILE, 1, 0), line(ONE, 1), line(FILE, 2)), FILE, 1));
        assertEquals(Option.none(), DiffCursor.index(stops, THREE, 1));
        assertEquals(Option.none(), DiffCursor.index(Vector.empty(), FILE, 0));
    }

    @Test
    void theCursorIsOnTheStopOfItsAnchorOrTheNearest() {
        // Line 4 is no stop: the nearest of its side of the file is line 3.
        assertAt(
                THREE,
                15,
                cursor(
                                STOPS,
                                20,
                                5,
                                15,
                                Option.of(new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 4)),
                                Option.none())
                        .get());
        assertAt(THREAD, 5, on(THREAD, 5));
    }

    @Test
    void aLineAsWideAsItsFileIsTintedWithPaddingTheAreaDrawsToItsEdge() {
        // Line 1 is a context line as wide as its file: it ends in its text, not in padding.
        Rows text = Rows.of(Vector.range(0, 20).map(row -> Line.from(Span.raw(" 1 │ "), Span.raw("abc"))));
        Style tint = Style.EMPTY.reversed();

        Line tinted = on(ONE, 4).tinted(text, tint).get(4);

        assertEquals("", List.ofAll(tinted.spans()).last().content());
        Line filled = TextWindow.filled(tinted, 12);
        assertEquals(12, filled.width());
        assertEquals(new Span("    ", tint), List.ofAll(filled.spans()).last());
    }

    @Test
    void theLinesOfARangeAreTintedAndMarkedInTheGutter() {
        Rows text = Rows.of(Vector.range(0, 20).map(row -> Line.from(Span.raw(" 1  1 │ "), Span.raw("x" + row))));
        Rows tinted = on(TWO, 11).marked().get().up().tinted(text, Style.EMPTY.reversed());

        assertEquals(" 1  1 ┃ x4", tinted.get(4).rawContent());
        assertEquals(" 1  1 ┃ x15", tinted.get(15).rawContent());
        assertEquals(" 1  1 │ x5", tinted.get(5).rawContent());
    }

    @Test
    void aBarOrALineIsTintedAsWideAsItsFileAndAThreadHasItsRuleReversed() {
        Rows text = Rows.of(Vector.range(0, 20).map(row -> switch (row) {
            case 5 -> Line.from(Span.raw("  "), Span.raw("┏━"), Span.raw(" bob"));
            case 6 -> Line.from(Span.raw("  "), Span.raw("┃ "), Span.raw("me no like"));
            default -> Line.from("x" + row);
        }));
        Style tint = Style.EMPTY.reversed();

        Line bar = on(FILE, 0).tinted(text, tint).get(3);
        assertEquals("x3      ", bar.rawContent());
        assertTrue(bar.spans().stream()
                .allMatch(span -> span.style().addModifiers().contains(Modifier.REVERSED)));

        Line rule = on(THREAD, 5).tinted(text, tint).get(5);
        assertTrue(rule.spans().get(1).style().addModifiers().contains(Modifier.REVERSED));
        assertFalse(rule.spans().get(0).style().addModifiers().contains(Modifier.REVERSED));
        // Only the stroke, not the space after it.
        Line body = on(THREAD, 5).tinted(text, tint).get(6);
        assertEquals("  ┃ me no like", body.rawContent());
        assertEquals(
                List.of(false, true, false, false),
                List.ofAll(body.spans()).map(span -> span.style().addModifiers().contains(Modifier.REVERSED)));

        assertEquals(text, on(LEAD, 0).tinted(text, tint));
    }

    // The split view (ADR 139) of a hunk of a context line, a removed line beside an added one, another added line
    // beside a blank half, and a context line: a bar, then a stop for each half of a row that holds a line.
    private static final Anchor LEFT_ONE = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.OLD, 1);
    private static final Anchor RIGHT_ONE = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 1);
    private static final Anchor REMOVED = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.OLD, 2);
    private static final Anchor ADDED = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 2);
    private static final Anchor ALSO_ADDED = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 3);
    private static final Anchor LEFT_LAST = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.OLD, 3);
    private static final Anchor RIGHT_LAST = new Anchor.OnLine(new RepoPath("a.txt"), DiffSide.NEW, 4);
    private static final Vector<Drawn.Stop> SPLIT = Vector.of(
            stop(FILE, 1, 0),
            half(LEFT_ONE, DiffSide.OLD, 1, 0),
            half(RIGHT_ONE, DiffSide.NEW, 1, 0),
            half(REMOVED, DiffSide.OLD, 2, 1),
            half(ADDED, DiffSide.NEW, 2, 2),
            half(ALSO_ADDED, DiffSide.NEW, 3, 3),
            half(LEFT_LAST, DiffSide.OLD, 4, 4),
            half(RIGHT_LAST, DiffSide.NEW, 4, 4));

    private static Drawn.Stop half(Anchor anchor, DiffSide side, int row, int order) {
        int column = side == DiffSide.OLD ? 0 : 6;
        return new Drawn.Stop(
                new Drawn.Mark(
                        anchor,
                        1,
                        side == DiffSide.OLD ? 5 : 100,
                        Option.of(new DiffStops.HunkAt(0, 0)),
                        Option.of(side),
                        column,
                        Option.none(),
                        order),
                row);
    }

    private static DiffCursor split(Anchor anchor) {
        return cursor(SPLIT, 5, 5, 0, Option.of(anchor), Option.none()).get();
    }

    @Test
    void inTheSplitViewJAndKKeepToTheSideOfTheCursor() {
        assertEquals(REMOVED, split(LEFT_ONE).down().anchor());
        // The row with only an added line is passed over on the left.
        assertEquals(LEFT_LAST, split(REMOVED).down().anchor());
        assertEquals(ALSO_ADDED, split(ADDED).down().anchor());
        assertEquals(REMOVED, split(LEFT_LAST).up().anchor());
        // From the bar, which is as wide as the area, on the side of the new file.
        assertEquals(RIGHT_ONE, split(FILE).down().anchor());
    }

    @Test
    void theBracketsTakeTheCursorToTheOtherSideOfItsRowOrTheClosestRowWithALineThere() {
        assertEquals(REMOVED, split(ADDED).toSide(DiffSide.OLD).get().anchor());
        assertEquals(ADDED, split(REMOVED).toSide(DiffSide.NEW).get().anchor());
        assertEquals(ADDED, split(ADDED).toSide(DiffSide.NEW).get().anchor());
        Anchor closest = split(ALSO_ADDED).toSide(DiffSide.OLD).get().anchor();
        assertTrue(closest.equals(REMOVED) || closest.equals(LEFT_LAST), closest.toString());
        // Off a line, as on the bar, they do nothing here: on a marker they show more lines.
        assertTrue(split(FILE).toSide(DiffSide.OLD).isEmpty());
        assertTrue(on(ONE, 0).toSide(DiffSide.OLD).isEmpty());
    }

    @Test
    void aClickPutsTheCursorOnTheHalfClickedAndABlankHalfDoesNothing() {
        assertEquals(REMOVED, split(FILE).clicked(2, 3, Option.of(5)).get().anchor());
        assertEquals(ADDED, split(FILE).clicked(2, 7, Option.of(5)).get().anchor());
        assertTrue(split(FILE).clicked(3, 3, Option.of(5)).isEmpty());
        assertEquals(FILE, split(FILE).clicked(0, 3, Option.of(5)).get().anchor());
    }

    @Test
    void aRangeOnOneSideOfTheSplitViewTintsTheLinesOfThatSideOnly() {
        Rows text =
                Rows.of(Vector.range(0, 5).map(row -> Line.from(Span.raw("1 │ a"), Span.raw("│"), Span.raw("1 │ b"))));
        Style tint = Style.EMPTY.reversed();

        Rows tinted = split(RIGHT_ONE).marked().get().down().down().tinted(text, tint);

        assertEquals(ALSO_ADDED, split(RIGHT_ONE).marked().get().down().down().anchor());
        // The right half of each row from the first to the third, the gutter marked; never the left one.
        assertEquals("1 │ a│1 ┃ b", tinted.get(2).rawContent());
        assertFalse(reversed(tinted.get(2), 0));
        assertTrue(reversed(tinted.get(2), 7));
        assertEquals("1 │ a│1 │ b", tinted.get(4).rawContent());
    }

    @Test
    void aRangeKeepsToTheSideItWasStartedOn() {
        DiffCursor ranged = split(REMOVED).marked().get();

        // The brackets leave the cursor where it is, and a click on the other half does nothing.
        assertEquals(REMOVED, ranged.toSide(DiffSide.NEW).get().anchor());
        assertTrue(ranged.clicked(2, 7, Option.of(5)).isEmpty());
        assertEquals(LEFT_LAST, ranged.clicked(4, 3, Option.of(5)).get().anchor());
        // A match of a search on the other side is outside the range.
        assertTrue(ranged.toLine(2, Option.of(DiffSide.NEW)).isEmpty());
        // A range from a line of the other side is dropped.
        assertTrue(DiffCursor.of(SPLIT, 0, 5, 5, 0, Option.of(ADDED), Option.of(REMOVED))
                .get()
                .mark()
                .isEmpty());
    }

    // The split view of two files: the bar of the second, as wide as the area, between a row of each.
    private static final Anchor OTHER_FILE = new Anchor.File(new RepoPath("b.txt"));
    private static final Anchor OTHER_LEFT = new Anchor.OnLine(new RepoPath("b.txt"), DiffSide.OLD, 1);
    private static final Anchor OTHER_RIGHT = new Anchor.OnLine(new RepoPath("b.txt"), DiffSide.NEW, 1);
    private static final Vector<Drawn.Stop> TWO_FILES = Vector.of(
            stop(FILE, 1, 0),
            half(LEFT_ONE, DiffSide.OLD, 1, 0),
            half(RIGHT_ONE, DiffSide.NEW, 1, 0),
            stop(OTHER_FILE, 1, 2),
            half(OTHER_LEFT, DiffSide.OLD, 3, 0),
            half(OTHER_RIGHT, DiffSide.NEW, 3, 0));

    @Test
    void jAndKKeepTheSideOfTheCursorOverAStopAsWideAsTheArea() {
        DiffCursor onLeft =
                cursor(TWO_FILES, 4, 4, 0, Option.of(LEFT_ONE), Option.none()).get();

        assertEquals(OTHER_FILE, onLeft.down().anchor());
        assertEquals(OTHER_LEFT, onLeft.down().down().anchor());
        DiffCursor below =
                cursor(TWO_FILES, 4, 4, 0, Option.of(OTHER_LEFT), Option.none()).get();
        assertEquals(LEFT_ONE, below.up().up().anchor());
    }

    @Test
    void onAStopAsWideAsTheAreaTheCursorIsOnTheSideItWasOnInTheFrameBefore() {
        assertEquals(
                LEFT_ONE,
                DiffCursor.of(TWO_FILES, 0, 4, 4, 0, Option.of(FILE), Option.none(), DiffSide.OLD)
                        .get()
                        .down()
                        .anchor());
        assertEquals(DiffSide.OLD, split(REMOVED).side());
        assertEquals(DiffSide.NEW, split(FILE).side());
    }

    @Test
    void aScrollPullsTheCursorAlongOnItsSide() {
        DiffCursor top =
                cursor(SPLIT, 5, 2, 0, Option.of(LEFT_ONE), Option.none()).get();
        // The top row on the screen holds the removed line and the added one: the cursor stays on the left.
        assertAt(REMOVED, 2, top.scrolled(2));
        DiffCursor bottom =
                cursor(SPLIT, 5, 2, 3, Option.of(LEFT_LAST), Option.none()).get();
        // Up, the row with only an added line is passed over on the left.
        assertAt(REMOVED, 1, bottom.scrolled(-2));
        assertAt(
                ADDED,
                2,
                cursor(SPLIT, 5, 2, 0, Option.of(RIGHT_ONE), Option.none())
                        .get()
                        .scrolled(2));
    }

    @Test
    void theBracketsLeaveTheCursorWhereItIsInAHunkWithoutALineOnThatSide() {
        // An added file, then a file with a removed line in a hunk of its own.
        Vector<Drawn.Stop> stops = Vector.of(
                stop(FILE, 1, 0),
                half(RIGHT_ONE, DiffSide.NEW, 1, 0),
                stop(OTHER_FILE, 1, 2),
                new Drawn.Stop(
                        new Drawn.Mark(
                                OTHER_LEFT,
                                1,
                                5,
                                Option.of(new DiffStops.HunkAt(1, 0)),
                                Option.of(DiffSide.OLD),
                                0,
                                Option.none(),
                                0),
                        3));

        DiffCursor added =
                cursor(stops, 4, 4, 0, Option.of(RIGHT_ONE), Option.none()).get();

        assertEquals(RIGHT_ONE, added.toSide(DiffSide.OLD).get().anchor());
    }

    @Test
    void aMatchOfASearchTakesTheCursorToItsHalf() {
        assertEquals(
                REMOVED, split(FILE).toLine(2, Option.of(DiffSide.OLD)).get().anchor());
        assertEquals(ADDED, split(FILE).toLine(2, Option.of(DiffSide.NEW)).get().anchor());
        assertEquals(ADDED, split(FILE).toLine(2).get().anchor());
    }

    private static boolean reversed(Line line, int column) {
        return Halves.slice(List.ofAll(line.spans()), column, column + 1)
                .forAll(span -> span.style().addModifiers().contains(Modifier.REVERSED));
    }
}
