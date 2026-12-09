package net.vanfleteren.jazygit.kernel.content.diff;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.vavr.collection.Array;
import io.vavr.collection.Iterator;
import io.vavr.collection.List;
import io.vavr.collection.Vector;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.FileVersion;
import net.vanfleteren.jazygit.core.git.model.LinePairs;
import net.vanfleteren.jazygit.core.git.model.ParsedDiff.ParsedLine;
import net.vanfleteren.jazygit.core.git.model.UnifiedDiff.DiffLine;
import net.vanfleteren.jazygit.core.git.model.UnifiedDiff.Hunk;
import net.vanfleteren.jazygit.kernel.content.diff.Pieces.Piece;
import net.vanfleteren.jazygit.kernel.content.diff.RichDiff.Change;
import net.vanfleteren.jazygit.kernel.content.diff.RichDiff.Highlight;
import net.vanfleteren.jazygit.kernel.content.diff.RichDiff.Pending;
import net.vanfleteren.jazygit.kernel.state.diff.Anchor;
import net.vanfleteren.jazygit.kernel.state.diff.DiffStops;
import net.vanfleteren.jazygit.kernel.state.diff.PlacedRemarks.LineRemarks;
import net.vanfleteren.jazygit.kernel.toolkit.text.Rows;
import net.vanfleteren.jazygit.kernel.toolkit.text.WordWrap;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.content.Drawn.Mark;
import net.vanfleteren.jazygit.kernel.ui.content.Halves;
import net.vanfleteren.jazygit.lib.syntax.Token;

/**
 * The hunks of a file laid out as in the unified view (ADR 44), or of a version of it shown in place of its diff (ADR
 * 102): each line under the one before it, after a gutter with its numbers in the old and the new file, in pairs where
 * they can be (ADR 83, {@link LinePairs}). A line wider than the area is wrapped on words when its drawing says so
 * (ADR 223, {@link WordWrap}): each row it goes on in starts with {@link #WRAPPED} after a gutter without numbers.
 *
 * @param file   the lines of the file
 * @param digits how many digits each column of its numbers takes
 * @param padded how many columns after the gutter its changed lines are padded to
 * @param width  how wide it is: its gutter and its widest line, or its bar if that is wider
 * @param blocks how the threads on it are drawn
 * @param blame  the column of its blame, if it is a version shown blamed (ADR 147)
 * @param room   how many columns of code a row of a line wrapped holds, if its lines are wrapped (ADR 223)
 * @param rows   the rows of each of its hunks
 * @param groups the rows of each of its hunks drawn together
 */
record UnifiedHunk(
        FileSections.Lines file,
        int digits,
        int padded,
        int width,
        Blocks blocks,
        Option<BlameColumn> blame,
        Option<Integer> room,
        Vector<Vector<Row>> rows,
        Vector<Vector<Group>> groups)
        implements HunkLayout {

    /**
     * What a row a line is wrapped onto starts with, where the marker of the line is (ADR 223).
     */
    static final String WRAPPED = "↪";

    /**
     * How many columns of code a row has to hold at least for a line to be wrapped onto rows (ADR 223): narrower, it is
     * cut off at the edge of the area, as it is not wrapped.
     */
    static final int LEAST_ROOM = 20;

    /**
     * The hunks of {@code file} laid out as in the unified view, as wide as its gutter and its widest line. The lines
     * of its hunk {@code asGiven}, and of a block a thread on several lines covers, are shown as git gives them, as are
     * all its lines when its drawing does not pair them, else in pairs where they can be (ADR 83).
     */
    static UnifiedHunk of(FileSections.Lines file, Option<Integer> asGiven) {
        Vector<ParsedLine> lines = file.lines();
        // A version shows its lines in their order in the file, never in pairs (ADR 102).
        boolean unpaired = file.fold().version().isDefined() || !file.drawing().paired();
        // A version shown blamed has the column of its blame before its numbers (ADR 147).
        Option<BlameColumn> blame =
                Gutter.blameColumn(lines, file.fold(), file.drawing().width(), file.styles());
        int gutter = blame.map(BlameColumn::width).getOrElse(0) + Gutter.numbersWidth(lines, file.fold());
        int lead = gutter + 1 + RichDiff.MARGIN.length();
        Option<Integer> room = Option.when(
                        file.drawing().wrapped(), () -> file.drawing().width() - lead)
                .filter(columns -> columns >= LEAST_ROOM);
        // A line wrapped is no wider than the area.
        int width = Math.max(
                RichDiff.width(file.bar()),
                file.measured()
                        .max()
                        .map(text -> lead
                                + room.map(columns -> Math.min(text, columns)).getOrElse(text))
                        .getOrElse(gutter));
        Vector<Row> rows = Vector.range(0, lines.size())
                .map(at -> new Row(
                        lines.get(at), file.measured().get(at), file.remarks().get(at)));
        Vector<Vector<Row>> byHunk = Vector.range(0, file.hunks().size()).map(at -> file.inHunk(rows, at));
        // A block a thread covers stays as git gives it, so its gutter marks the lines the thread is on in a run.
        Vector<Vector<Group>> groups = file.hunks()
                .zipWithIndex((hunk, at) -> (asGiven.contains(at) || unpaired
                                ? List.range(0, hunk.lines().size()).map(List::of)
                                : LinePairs.groups(
                                        hunk.lines(),
                                        line -> byHunk.get(at)
                                                .get(line)
                                                .remarks()
                                                .covered()))
                        .map(Group::new)
                        .toVector());
        return new UnifiedHunk(
                file,
                Gutter.digits(lines, file.fold()),
                width - gutter,
                width,
                new Blocks(gutter + 2, RemarkLines.blockWidth(width), file.style()),
                blame,
                room,
                byHunk,
                groups);
    }

    @Override
    public FileSections.MarkerAt markerAt() {
        return new FileSections.MarkerAt(file.path(), rule(), width, styles());
    }

    /**
     * A rule where a hunk starts, which stands in for git's {@code @@ -a,b +c,d @@}, whose numbers the gutter shows
     * already. Not the section heading git gives after them: it is a line from above the hunk, which reads as one of
     * its own. A header whose numbers cannot be read, whose lines are not numbered, follows the rule as git printed
     * it. The first hunk of a file has no rule, as the bar of the file marks where it starts, unless its header has to
     * be shown.
     */
    @Override
    public List<Marked> heading(int at) {
        Hunk hunk = file.hunks().get(at).hunk();
        return hunk.header().isEmpty() || (at == 0 && hunk.numbered())
                ? List.empty()
                : List.of(Marked.plain(
                        hunk.numbered()
                                ? Line.from(rule())
                                : Line.from(
                                        rule(), RichDiff.styled(hunk.header(), Theme.Classes.DIFF_HUNK, styles()))));
    }

    /**
     * The lines of hunk {@code at}, its rows cut into groups ({@link LinePairs}), each group followed by the threads
     * after its lines.
     */
    @Override
    public List<Pending> hunk(int at, boolean followed) {
        Hunk hunk = file.hunks().get(at).hunk();
        Vector<Row> shown = rows.get(at);
        Vector<Group> grouped = groups.get(at);
        // The lines of a hunk whose numbers cannot be read keep their prefix as git printed it, which a search
        // leaves out (ADR 126).
        int prefix = hunk.numbered() ? 0 : Rows.Source.prefix(hunk.header());
        // One for the hunk, which each of its lines holds: a long hunk has tens of thousands. The lines of a version
        // have none, so no range is started on them: a range is of the diff (ADR 102).
        Option<DiffStops.HunkAt> range = Option.when(version().isEmpty(), () -> new DiffStops.HunkAt(file.index(), at));
        // No line of the diff is wider than the bar of its file, which is as wide as the file: each is measured at most
        // that wide without being drawn.
        Option<Integer> within = Option.some(width);
        return grouped.zipWithIndex((group, g) -> (Pending) () -> {
                    List<Row> threaded = group.lines()
                            .map(shown::get)
                            .filter(row -> !row.remarks().threads().isEmpty());
                    return group.lines()
                            .<Marked>flatMap(order -> {
                                Row member = shown.get(order);
                                DiffLine line = member.parsed().line();
                                Option<List<Integer>> cuts = cuts(member);
                                int wrapped = cuts.map(List::size).getOrElse(0);
                                Marked.Unified marked = new Marked.Unified(
                                        () -> cuts.map(wraps -> row(member, wraps, 0))
                                                .getOrElse(() -> line(member)),
                                        Anchor.of(file.path(), line)
                                                .map(on -> new Mark(
                                                        on,
                                                        1 + wrapped,
                                                        width,
                                                        range,
                                                        Option.none(),
                                                        0,
                                                        RichDiff.leftOfContext(file.path(), line),
                                                        order))
                                                .toList(),
                                        List.empty(),
                                        within,
                                        () -> cuts.map(wraps -> wrappedSource(member, wraps))
                                                .getOrElse(() -> source(member, prefix)),
                                        0);
                                // The rows a line is wrapped onto (ADR 223), which only the line itself is searched
                                // for.
                                return List.of(marked)
                                        .appendAll(List.rangeClosed(1, wrapped)
                                                .map(next -> new Marked.Unified(
                                                        () -> row(member, cuts.get(), next),
                                                        List.empty(),
                                                        List.empty(),
                                                        within,
                                                        () -> new Rows.Source("", 0),
                                                        0)))
                                        // The gutter of a line of a version shown blamed stays where it is when the
                                        // code scrolls sideways (ADR 147).
                                        .map(row -> blame.isDefined() ? row.keeping(width - padded) : row);
                            })
                            .appendAll(threaded.zipWithIndex()
                                    .flatMap(row -> blocks.threads(
                                            row._1().remarks().threads(),
                                            Anchor.of(
                                                    file.path(),
                                                    row._1().parsed().line()),
                                            followed || g < grouped.size() - 1 || row._2() < threaded.size() - 1,
                                            styles())));
                })
                .toList();
    }

    @Override
    public Marked placed(Marked line) {
        return line;
    }

    private Theme.SpanStyles styles() {
        return file.styles();
    }

    private Option<FileVersion> version() {
        return file.fold().version();
    }

    /**
     * The rule in the gutter that marks where a hunk starts.
     */
    private Span rule() {
        return Gutter.rule(2 * digits + 1, styles());
    }

    /**
     * The gutter of {@code row}: the column of its blame, if any, then the numbers of its line, and where a review
     * thread ends on it, or covers it, a mark (ADR 55).
     */
    private List<Span> gutter(Row row) {
        DiffLine line = row.parsed().line();
        LineRemarks remarks = row.remarks();
        return blamed(line)
                .appendAll(Gutter.spans(
                        numbers(line), line.kind(), !remarks.threads().isEmpty(), remarks.covered(), styles()));
    }

    /**
     * The column of the blame beside {@code line}, if the version shown is blamed (ADR 147).
     */
    private List<Span> blamed(DiffLine line) {
        return blame.map(column -> column.beside(version().flatMap(shown -> shown.number(line))))
                .getOrElse(List.empty());
    }

    /**
     * The numbers of {@code line} in its gutter: in the old and the new file, or in the version shown (ADR 102), in one
     * column when it is shown blamed (ADR 147).
     */
    private String numbers(DiffLine line) {
        return version()
                .map(shown -> blame.isDefined()
                        ? Gutter.number(shown.number(line), digits)
                        : Gutter.versionNumber(shown, line, digits))
                .getOrElse(
                        () -> Gutter.number(line.oldNumber(), digits) + " " + Gutter.number(line.newNumber(), digits));
    }

    /**
     * What the line of {@code row} is searched in (ADR 126): its text, without the first {@code prefix} characters
     * of a line kept as git printed it, after its gutter and its marker, which a note has none of. Its gutter is as
     * long whatever marks are in it ({@link #gutter}), after the column of its blame, if any, which is not searched
     * (ADR 147).
     */
    private Rows.Source source(Row row, int prefix) {
        DiffLine line = row.parsed().line();
        int marker = line.kind() == DiffLine.Kind.NOTE ? 0 : 1 + RichDiff.MARGIN.length();
        Rows.Source text = Rows.Source.cut(line.text(), prefix);
        return new Rows.Source(
                text.text(),
                BlameColumn.length(blamed(line)) + numbers(line).length() + Gutter.END.length() + marker + text.from());
    }

    /**
     * The line of {@code row} after its gutter, with its segments, and its tokens if it was lexed and the file's code
     * is coloured. Changed lines are padded to {@link #padded}, so their background makes a block, which the area
     * draws as far as its edge (ADR 80).
     */
    private Line line(Row row) {
        DiffLine line = row.parsed().line();
        List<Span> gutter = gutter(row);
        Option<Array<Token>> tokens = file.has(Highlight.SYNTAX) ? row.parsed().tokens() : Option.none();
        return switch (line.kind()) {
            case CONTEXT ->
                tokens.map(lexed -> Line.from(Iterator.concat(
                                        gutter,
                                        List.of(Span.raw(" " + RichDiff.MARGIN)),
                                        Pieces.of(row.parsed().words(), lexed)
                                                .iterator()
                                                .map(piece -> Pieces.context(piece, styles())))
                                .toJavaList()))
                        .getOrElse(() -> Line.from(
                                Iterator.concat(gutter, List.of(Span.raw(" " + RichDiff.MARGIN + line.text())))
                                        .toJavaList()));
            case NOTE ->
                Line.from(Iterator.concat(gutter, List.of(RichDiff.styled(line.text(), Theme.Classes.DIM, styles())))
                        .toJavaList());
            case ADDED -> changed(row, gutter, tokens, Change.ADDED);
            case REMOVED -> changed(row, gutter, tokens, Change.REMOVED);
        };
    }

    /**
     * The changed line of {@code row}: its marker and its unchanged parts in the line class of {@code change}, its
     * changed words in its word class if they are highlighted, padded to {@link #padded}. Its code is coloured by its
     * {@code tokens} if it was lexed, unless the line class gives it no background: then its colour is what tells it
     * is changed, and a line of tokens only would look like context. In a version of the file, its marker is blank
     * when the line class gives it a background, which tells it is changed already (ADR 102).
     */
    private Line changed(Row row, List<Span> gutter, Option<Array<Token>> tokens, Change change) {
        Theme.SpanStyles styles = styles();
        boolean tinted = styles.of(change.lineClass()).bg().isPresent();
        Option<Array<Token>> coloured = tokens.filter(ignored -> tinted);
        String marker = tinted && version().isDefined() ? " " : change.marker();
        List<Piece> pieces = Pieces.of(row.parsed().words(), coloured.getOrElse(Array.empty()));
        // Each piece is drawn as a span by itself, and pieces cut from a grapheme, like an emoji from its variation
        // selector, are narrower together than their text: only a line of one piece is as wide as it was measured.
        int used = 1
                + RichDiff.MARGIN.length()
                + (pieces.size() == 1
                        ? row.measured()
                        : pieces.map(piece -> RichDiff.width(piece.text()))
                                .sum()
                                .intValue());
        return Line.from(Iterator.concat(
                        gutter,
                        List.of(RichDiff.styled(marker + RichDiff.MARGIN, change.lineClass(), styles)),
                        pieces.iterator().map(piece -> {
                            String cssClass = piece.changed() && file.has(Highlight.WORDS)
                                    ? change.wordClass()
                                    : change.lineClass();
                            return coloured.isDefined()
                                    ? Pieces.changedCode(piece, cssClass, styles)
                                    : RichDiff.styled(piece.text(), cssClass, styles);
                        }),
                        List.of(RichDiff.styled(" ".repeat(Math.max(0, padded - used)), change.lineClass(), styles)))
                .toJavaList());
    }

    /**
     * Where the text of the line of {@code row} is cut onto the rows after it (ADR 223, {@link WordWrap}), if it is
     * wrapped: a line, but a note, wider than a row holds, so never one of a hunk whose numbers cannot be read, which
     * has notes only. None of them when it is only the spaces at its end that go past the area.
     */
    private Option<List<Integer>> cuts(Row row) {
        DiffLine line = row.parsed().line();
        return room.filter(columns -> row.measured() > columns && line.kind() != DiffLine.Kind.NOTE)
                .map(columns -> WordWrap.cuts(line.text(), columns));
    }

    /**
     * Row {@code at} of the line of {@code row} wrapped where {@code cuts} says (ADR 223): the first with its gutter
     * and marker, the others after {@link #continuation}, each with what of its code is between its cuts, cut at the
     * edge of the area, which only the spaces it ends with go past. A changed line is padded to it on each of its rows.
     */
    private Line row(Row row, List<Integer> cuts, int at) {
        List<Span> whole = List.ofAll(line(row).spans());
        int code = codeStart(row.parsed().line());
        List<Span> lead = at == 0 ? chars(whole, 0, code) : continuation(row);
        int until = at < cuts.size() ? code + cuts.get(at) : Integer.MAX_VALUE;
        List<Span> shown =
                Halves.slice(lead.appendAll(chars(whole, code + (at == 0 ? 0 : cuts.get(at - 1)), until)), 0, width);
        int used = shown.map(Span::width).sum().intValue();
        return Line.from(change(row.parsed().line().kind())
                .map(change -> shown.append(
                        RichDiff.styled(" ".repeat(Math.max(0, width - used)), change.lineClass(), styles())))
                .getOrElse(shown)
                .toJavaList());
    }

    /**
     * What a row the line of {@code row} is wrapped onto starts with (ADR 223): a gutter as wide as the line's, blank
     * but for its rule and the mark of a thread that covers it, then {@link #WRAPPED} where its marker is, in the
     * class of its line if it changed.
     */
    private List<Span> continuation(Row row) {
        DiffLine line = row.parsed().line();
        return blame.map(column -> column.beside(Option.none()))
                .getOrElse(List.empty())
                .appendAll(Gutter.spans(
                        " ".repeat(numbers(line).length()),
                        line.kind(),
                        false,
                        row.remarks().covered(),
                        styles()))
                .append(RichDiff.styled(
                        WRAPPED + RichDiff.MARGIN,
                        change(line.kind()).map(Change::lineClass).getOrElse(Theme.Classes.DIFF_LINE_NUMBER),
                        styles()));
    }

    /**
     * What the line of {@code row}, wrapped where {@code cuts} says, is searched in (ADR 126, 223): its text, as a
     * line drawn whole, going on in each row after it after {@link #continuation}. It has no prefix to leave out: a
     * hunk whose numbers cannot be read has notes only, which are not wrapped.
     */
    private Rows.Source wrappedSource(Row row, List<Integer> cuts) {
        Rows.Source whole = source(row, 0);
        int lead = continuation(row).map(span -> span.content().length()).sum().intValue();
        return new Rows.Source(whole.text(), whole.from(), cuts.map(at -> new Rows.Source.Wrap(at, lead)));
    }

    /**
     * The index of the character of the line drawn of {@code line}, but a note, that its text starts at: after the
     * column of its blame, if any, its numbers, the end of its gutter and its marker.
     */
    private int codeStart(DiffLine line) {
        return BlameColumn.length(blamed(line))
                + numbers(line).length()
                + Gutter.END.length()
                + 1
                + RichDiff.MARGIN.length();
    }

    /**
     * How a line of {@code kind} is drawn when it changed.
     */
    private static Option<Change> change(DiffLine.Kind kind) {
        return switch (kind) {
            case ADDED -> Option.some(Change.ADDED);
            case REMOVED -> Option.some(Change.REMOVED);
            case CONTEXT, NOTE -> Option.none();
        };
    }

    /**
     * The characters of {@code spans} from {@code from} up to {@code until}, each kept in the style of its span.
     */
    private static List<Span> chars(List<Span> spans, int from, int until) {
        List<Integer> starts =
                spans.scanLeft(0, (at, span) -> at + span.content().length());
        return spans.zip(starts).flatMap(at -> {
            String text = at._1().content();
            int start = Math.clamp(from - at._2(), 0, text.length());
            int end = Math.clamp(until - (long) at._2(), 0, text.length());
            return Option.when(
                    start < end,
                    () -> new Span(text.substring(start, end), at._1().style()));
        });
    }

    /**
     * A line of a file with what drawing it takes besides the layout of its file: how many columns its text was
     * {@code measured} at, and the review threads on it.
     */
    record Row(ParsedLine parsed, int measured, LineRemarks remarks) {}

    /**
     * The indexes of the lines of a hunk drawn together, as {@link LinePairs} groups them.
     */
    record Group(List<Integer> lines) {}
}
