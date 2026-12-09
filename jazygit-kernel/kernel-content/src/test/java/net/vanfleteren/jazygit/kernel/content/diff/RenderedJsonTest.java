package net.vanfleteren.jazygit.kernel.content.diff;

import static org.junit.jupiter.api.Assertions.*;

import dev.tamboui.text.Span;
import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.collection.Vector;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.util.stream.Collectors;
import net.vanfleteren.jazygit.core.git.model.FileVersion;
import net.vanfleteren.jazygit.core.git.model.ParsedDiff;
import net.vanfleteren.jazygit.core.repo.RepoPath;
import net.vanfleteren.jazygit.kernel.state.diff.Anchor;
import net.vanfleteren.jazygit.kernel.state.diff.DiffSide;
import net.vanfleteren.jazygit.kernel.state.diff.Expansion;
import net.vanfleteren.jazygit.kernel.state.diff.Rendered;
import net.vanfleteren.jazygit.kernel.toolkit.text.TextWidth;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.content.Drawn;
import org.junit.jupiter.api.Test;

/**
 * A version of a JSON file rendered (ADR 122).
 */
class RenderedJsonTest {

    @Test
    void fieldsAreDrawnAsATreeInTheOrderOfTheFile() {
        List<String> rows = text("""
                {
                  "version": 3,
                  "flags": {
                    "b": {"enabled": true},
                    "a": {"enabled": false, "owner": "someone with a long name", "rollout": 100, "x": 1}
                  }
                }""");

        assertEquals(
                List.of(
                        "version  3",
                        "flags {2}",
                        "├── b  {enabled: true}",
                        "└── a {4}",
                        "    ├── enabled  false",
                        "    ├── owner  \"someone with a long name\"",
                        "    ├── rollout  100",
                        "    └── x  1"),
                rows);
    }

    @Test
    void eachRowStandsForItsLinesAndIsAStopByItsPath() {
        List<RenderedTree.TreeRow> rows = rows("""
                {
                  "a": [1, 2],
                  "b": {
                    "c/d": {"e": [1]}
                  }
                }""", HashMap.empty());

        assertEquals(
                List.of(Option.of("/a"), Option.of("/b"), Option.of("/b/c~1d"), Option.of("/b/c~1d/e")),
                rows.map(RenderedTree.TreeRow::pointer));
        assertEquals(List.of(List.of(2), List.of(3), List.of(4), List.of(4)), rows.map(RenderedTree.TreeRow::lines));
    }

    @Test
    void aNodeOfMoreThanTwentyEntriesStartsClosedWithAPreview() {
        String json = "{\"many\": ["
                + List.range(0, 25)
                        .map(at -> "{\"id\": " + at + ", \"v\": " + at + "}")
                        .mkString(", ") + "], \"few\": {\"a\": [1], \"b\": [2]}}";

        assertEquals(List.of("many [25]  {id, v}", "few {2}", "├── a  [1]", "└── b  [2]"), text(json));
    }

    @Test
    void whatTheUserChoseOverridesHowANodeStarts() {
        String json = "{\"many\": [" + List.range(0, 21).mkString(", ") + "], \"few\": {\"a\": [1], \"b\": [2]}}";

        List<String> rows = text(json, HashMap.of("/many", true, "/few", false), 60);

        assertEquals("many [21]", rows.head());
        assertEquals("few {2}  a, b", rows.last());
    }

    @Test
    void manyScalarsArePackedToTheWidth() {
        String json = "{\"n\": [" + List.range(100, 130).mkString(", ") + "]}";

        List<String> rows = text(json, HashMap.of("/n", true), 40);

        assertEquals("n [30]", rows.head());
        assertEquals("├── 0–4    100, 101, 102, 103, 104", rows.get(1));
        assertEquals("└── 25–29  125, 126, 127, 128, 129", rows.last());
    }

    @Test
    void aVersionRenderedLeavesTheLastColumnOfItsAreaBlank() {
        // Forty digits pack into rows 36 columns wide in the 38 after the gutter, but 33 wide in 37.
        String json = "{\"n\": [" + List.fill(40, "1").mkString(", ") + "]}";
        String diff = "diff --git a/a.json b/a.json\n--- a/a.json\n+++ b/a.json\n@@ -1,1 +1,1 @@\n " + json + "\n";

        List<String> rows = drawnText(drawn(diff, FileVersion.NEW, false, HashMap.of("/n", true)))
                .tail();

        // The gutter, then the rows as packed one column narrower than the area after it.
        assertEquals(
                text(json, HashMap.of("/n", true), 40 - RenderedVersion.GUTTER - 1)
                        .map(row -> ("  " + row).stripTrailing()),
                rows);
    }

    @Test
    void anArrayOfRecordsIsATable() {
        List<String> rows = text("""
                {"checks": [
                  {"name": "verify", "seconds": 388},
                  {"name": "native-image", "seconds": 0}
                ]}""");

        assertEquals(
                List.of(
                        "checks [2]",
                        "│      name          seconds",
                        "├── 0  verify            388",
                        "└── 1  native-image        0"),
                rows);
    }

    @Test
    void theKeysOfATableAreNoStop() {
        List<RenderedTree.TreeRow> rows = rows("[{\"a\": 1}, {\"a\": 2}]", HashMap.empty());

        assertEquals(List.of(Option.none(), Option.of("/0"), Option.of("/1")), rows.map(RenderedTree.TreeRow::pointer));
    }

    @Test
    void anObjectInAnArrayIsNamedByAFieldWhichItDoesNotRepeat() {
        List<String> rows = text("""
                [
                  {"size": 1, "name": "build", "steps": [{"run": "mvn", "seconds": 12}]},
                  {"size": 2, "steps": [{"run": "gh", "seconds": 3}]}
                ]""");

        assertEquals(
                List.of(
                        "0  name: \"build\" {3}",
                        "├── size  1",
                        "└── steps [1]",
                        "    └── 0  {run: \"mvn\", seconds: 12}",
                        "1  size: 2 {2}",
                        "└── steps [1]",
                        "    └── 0  {run: \"gh\", seconds: 3}"),
                rows);
    }

    @Test
    void aClosedNodeShowsAsMuchOfWhatItHoldsAsFitsButNotTheFieldThatNamesIt() {
        String json = "[{\"name\": \"build\", \"runner\": {\"os\": [\"x\"]}, \"cache\": [{\"a\": 1}]}, {\"keys\": {"
                + List.range(0, 30)
                        .map(at -> "\"key-" + at + "\": [" + at + "]")
                        .mkString(", ") + "}}]";

        List<String> rows = text(json, HashMap.of("/0", false, "/1/keys", false), 80);

        assertEquals("0  name: \"build\" {3}  runner, cache", rows.head());
        assertEquals("└── keys {30}  key-0, key-1, key-2, key-3, key-4, …", rows.last());
    }

    @Test
    void ofAKeyWrittenTwiceTheLastIsDrawnWhereItIsWrittenAndStandsForAll() {
        List<RenderedTree.TreeRow> rows = rows("""
                {
                  "name": "first",
                  "size": 1,
                  "name": "last"
                }""", HashMap.empty());

        assertEquals(List.of("size  1", "name  \"last\"  (also on line 2, ignored)"), rows.map(RenderedJsonTest::text));
        assertEquals(List.of(4, 2), rows.last().lines());
    }

    @Test
    void scalarsKeepHowTheyAreWrittenAndNewlinesShowAsArrows() {
        assertEquals(List.of("n  1e3", "s  \"a↵b\"", "z  null"), text("{\"n\": 1e3, \"s\": \"a\\nb\", \"z\": null}"));
    }

    @Test
    void wideValuesArePackedIntoRowsNoWiderThanTheArea() {
        List<String> rows = text(List.fill(40, "\"東京\"").mkString("[", ", ", "]"), HashMap.empty(), 80);

        assertTrue(rows.size() > 1, rows.toString());
        assertTrue(
                rows.forAll(row -> TextWidth.of(row) <= 80),
                rows.map(TextWidth::of).toString());
    }

    @Test
    void thePreviewOfAClosedObjectStopsAtTheKeyThatPassesItsColumns() {
        String keys = List.range(0, 21)
                .map(at -> "\"東京東京" + (char) ('a' + at) + "\": " + at)
                .mkString("{\"m\": {", ", ", "}}");

        assertEquals(List.of("m {21}  東京東京a, 東京東京b, 東京東京c, …"), text(keys));
    }

    @Test
    void theColumnsOfATableAreAsWideAsTheyAreDrawnACharacterOfTwoColumnsCountingTwo() {
        List<String> rows = text("""
                {"cities": [
                  {"name": "東京", "people": 37400068},
                  {"name": "Zürich", "people": 421878}
                ]}""").map(String::stripTrailing);

        assertEquals(
                List.of("cities [2]", "│      name    people", "├── 0  東京    37400068", "└── 1  Zürich    421878"),
                rows);
        assertEquals(TextWidth.of(rows.get(2)), TextWidth.of(rows.get(3)));
    }

    @Test
    void aRootScalarOrAnEmptyRootIsOneRow() {
        assertEquals(List.of("\"just\""), text("\"just\""));
        assertEquals(List.of("[]"), text("[]"));
    }

    @Test
    void textThatIsNoJsonSaysWhy() {
        assertEquals(
                Either.left("Not rendered: line 2, column 8, unexpected 'true'"),
                RenderedTree.rows(
                                Rendered.JSON,
                                Vector.of("[1,", "  true true]"),
                                false,
                                80,
                                HashMap.empty(),
                                Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
        assertEquals(
                Either.left("Not rendered: line 1, column 11, unexpected string"),
                RenderedTree.rows(
                                Rendered.JSON,
                                Vector.of("{\"a\": \"b\" \"c\"}"),
                                false,
                                80,
                                HashMap.empty(),
                                Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
        assertEquals(
                Either.left("Not rendered: line 1, column 8, unexpected end"),
                RenderedTree.rows(
                                Rendered.JSON,
                                Vector.of("{\"a\": 1"),
                                false,
                                80,
                                HashMap.empty(),
                                Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
    }

    @Test
    void aLineBreakInAStringSaysSo() {
        assertEquals(
                Either.left("Not rendered: line 1, column 4, unexpected line break"),
                RenderedTree.rows(
                                Rendered.JSON,
                                Vector.of("[\"a", "b\"]"),
                                false,
                                80,
                                HashMap.empty(),
                                Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
    }

    @Test
    void aCharacterThatDrawsNothingOrBadlyIsNamedByItsCodePoint() {
        assertEquals(
                Either.left("Not rendered: line 1, column 4, unexpected character U+0009"),
                RenderedTree.rows(
                                Rendered.JSON,
                                Vector.of("[\"a\tb\"]"),
                                false,
                                80,
                                HashMap.empty(),
                                Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
        assertEquals(
                Either.left("Not rendered: line 1, column 4, unexpected character U+000D"),
                RenderedTree.rows(
                                Rendered.JSON,
                                Vector.of("[\"a\rb\"]"),
                                false,
                                80,
                                HashMap.empty(),
                                Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
        assertEquals(
                Either.left("Not rendered: line 1, column 6, unexpected character U+00A0"),
                RenderedTree.rows(
                                Rendered.JSON,
                                Vector.of("{\"a\":\u00A01}"),
                                false,
                                80,
                                HashMap.empty(),
                                Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
    }

    @Test
    void aFileStartingWithAByteOrderMarkIsRendered() {
        assertEquals(List.of("a  1"), text("\uFEFF{\n  \"a\": 1\n}"));
    }

    @Test
    void aLongArrayOfScalarsIsPackedAndALongTableDrawnInTimeLinearInThem() {
        String numbers = List.range(0, 20_000).mkString("{\"a\": [", ",\n", "]}");
        String records = List.range(0, 20_000)
                .map(at -> "{\"id\": " + at + ", \"x\": \"v\"}")
                .mkString("{\"b\": [", ",\n", "]}");

        long started = System.nanoTime();
        List<String> packed = text(numbers, HashMap.of("/a", true), 120);
        List<String> table = text(records, HashMap.of("/b", true), 120);
        long millis = (System.nanoTime() - started) / 1_000_000;

        assertEquals("└── 19993–19999  19993, 19994, 19995, 19996, 19997, 19998, 19999", packed.last());
        assertEquals(20_002, table.size());
        // Quadratic, the packing took eleven seconds and the table one.
        assertTrue(millis < 3_000, millis + " ms");
    }

    @Test
    void aVersionCutShortIsNotRendered() {
        assertEquals(
                Either.left("Not rendered: the file is too long to render as JSON"),
                RenderedTree.rows(Rendered.JSON, Vector.of("{}"), true, 80, HashMap.empty(), Theme.SpanStyles.NONE)
                        .map(rows -> rows.size()));
    }

    @Test
    void theNewVersionShowsItsBarThenItsRowsWithAMarkerBesideThoseThatChanged() {
        List<String> lines = drawnText(drawn(CONFIG, FileVersion.NEW, false));

        assertEquals(" new version  a.json", lines.head());
        assertEquals(List.of("  few {2}", "+ ├── a  [2]", "  └── b  [2]", "  n  1"), lines.tail());
    }

    @Test
    void eachRowIsAStopButTheBarIsOneToo() {
        Drawn drawn = drawn(CONFIG, FileVersion.NEW, false);

        assertEquals(
                List.of(
                        new Anchor.File(new RepoPath("a.json")),
                        new Anchor.Node(
                                new RepoPath("a.json"),
                                "/few",
                                new Anchor.OnLine(new RepoPath("a.json"), DiffSide.NEW, 2)),
                        new Anchor.Node(
                                new RepoPath("a.json"),
                                "/few/a",
                                new Anchor.OnLine(new RepoPath("a.json"), DiffSide.NEW, 3)),
                        new Anchor.Node(
                                new RepoPath("a.json"),
                                "/few/b",
                                new Anchor.OnLine(new RepoPath("a.json"), DiffSide.NEW, 4)),
                        new Anchor.Node(
                                new RepoPath("a.json"),
                                "/n",
                                new Anchor.OnLine(new RepoPath("a.json"), DiffSide.NEW, 6))),
                drawn.stops().map(stop -> stop.mark().anchor()));
    }

    @Test
    void aClosedNodeIsMarkedWhenALineInItChanged() {
        Drawn drawn = drawn(CONFIG, FileVersion.NEW, false, HashMap.of("/few", false));

        assertEquals(List.of("+ few {2}  a, b", "  n  1"), drawnText(drawn).tail());
    }

    @Test
    void theOriginalMarksWhatChangedAsRemoved() {
        assertEquals(
                "- ├── a  [1]",
                drawnText(drawn(CONFIG, FileVersion.ORIGINAL, false)).get(2));
    }

    @Test
    void jsonThatCannotBeReadIsItsSourceAfterALineThatSaysWhy() {
        String broken =
                "diff --git a/a.json b/a.json\n--- a/a.json\n+++ b/a.json\n@@ -1,2 +1,2 @@\n-[1,\n+[1,,\n  2]\n";
        Drawn drawn = drawn(broken, FileVersion.NEW, false);

        assertEquals(
                List.of("Not rendered: line 1, column 4, unexpected ','", "+ [1,,", "     ^", "   2]"),
                drawnText(drawn).tail());
        assertEquals(
                List.of(new Anchor.File(new RepoPath("a.json"))),
                drawn.stops().map(stop -> stop.mark().anchor()));
    }

    @Test
    void aVersionCutShortIsItsSource() {
        assertEquals(
                "Not rendered: the file is too long to render as JSON",
                drawnText(drawn(CONFIG, FileVersion.NEW, true)).get(1));
    }

    private static final String CONFIG = "diff --git a/a.json b/a.json\n--- a/a.json\n+++ b/a.json\n"
            + "@@ -1,7 +1,7 @@\n"
            + " {\n"
            + "   \"few\": {\n"
            + "-    \"a\": [1],\n"
            + "+    \"a\": [2],\n"
            + "     \"b\": [2]\n"
            + "   },\n"
            + "   \"n\": 1\n"
            + " }\n";

    private static Drawn drawn(String diff, FileVersion version, boolean cut) {
        return drawn(diff, version, cut, HashMap.empty());
    }

    private static Drawn drawn(String diff, FileVersion version, boolean cut, Map<String, Boolean> nodes) {
        ParsedDiff.ParsedFile whole = ParsedDiff.of(diff).files().head();
        return RichDiff.drawn(
                new Expansion.Folded(
                        new ParsedDiff(List.empty(), List.of(version.of(whole))),
                        HashMap.of(new RepoPath("a.json"), Expansion.Fold.of(version, cut, 1, true, nodes))),
                Option.none(),
                Option.none(),
                RichDiff.Drawing.of(Theme.SpanStyles.NONE).withWidth(40));
    }

    private static List<String> drawnText(Drawn drawn) {
        return drawn.lines()
                .map(line -> line.spans().stream().map(Span::content).collect(Collectors.joining()))
                .map(String::stripTrailing);
    }

    private static List<String> text(String json) {
        return text(json, HashMap.empty(), 80);
    }

    private static List<String> text(String json, Map<String, Boolean> chose, int width) {
        return RenderedTree.rows(
                        Rendered.JSON, Vector.of(json.split("\n", -1)), false, width, chose, Theme.SpanStyles.NONE)
                .get()
                .map(RenderedJsonTest::text);
    }

    private static String text(RenderedTree.TreeRow row) {
        return row.line().spans().stream().map(Span::content).collect(Collectors.joining());
    }

    private static List<RenderedTree.TreeRow> rows(String json, Map<String, Boolean> chose) {
        return RenderedTree.rows(
                        Rendered.JSON, Vector.of(json.split("\n", -1)), false, 80, chose, Theme.SpanStyles.NONE)
                .get();
    }
}
