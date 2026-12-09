package net.vanfleteren.jazygit.features.branches.tag.content;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tamboui.text.Line;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.SampleData;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.features.branches.panes.branches.BranchesPanel;
import net.vanfleteren.jazygit.features.branches.tag.TagsMsg;
import net.vanfleteren.jazygit.features.branches.tag.TagsView;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.view.BranchesTab;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.content.Mirrored;
import net.vanfleteren.jazygit.kernel.ui.content.Shown;
import org.junit.jupiter.api.Test;

/**
 * The tags as a tab of the branches pane (ADR 216): their rows, what highlighting one asks for, and what the content
 * panel shows of the highlighted one.
 */
class TagsShownTest {

    private static final Instant NOW = Instant.ofEpochSecond(1_000_000);
    private static final Sha COMMIT = new Sha("c".repeat(40));
    private static final Sha OBJECT = new Sha("d".repeat(40));
    static final TagEntry LIGHT = new TagEntry(new Tag("v1"), COMMIT, Option.none(), NOW.minusSeconds(120), "Fix it");
    static final TagEntry ANNOTATED = new TagEntry(
            new Tag("v2"),
            COMMIT,
            Option.of(new TagEntry.Annotation(OBJECT, "Ada", "Release 2\n\nWith notes")),
            NOW.minusSeconds(7_200),
            "Release 2");
    private static final Model SHOWN = TestModels.loaded(SampleData.git())
            .withNow(NOW)
            .withPart(TagsView.PART, TagsView.NONE.withTags(new Loadable.Loaded<>(List.of(ANNOTATED, LIGHT))))
            .mapRepoView(view -> view.withTab(BranchesPanel.PANE, TagsView.TAB));

    @Test
    void aRowIsTheNameInAColumnAsWideAsTheLongestThenTheSubject() {
        TagEntry longer = new TagEntry(new Tag("release-2"), COMMIT, Option.none(), NOW, "Ship");
        int width = TagsShown.nameWidth(List.of(LIGHT, longer, ANNOTATED));

        assertEquals(9, width);
        assertEquals("v1        Fix it", TagsShown.row(LIGHT, width).text());
        assertEquals("release-2 Ship", TagsShown.row(longer, width).text());
        assertEquals(0, TagsShown.nameWidth(List.empty()));
    }

    @Test
    void highlightingATagTellsTheTagsOnce() {
        TagsView view = SHOWN.part(TagsView.PART);

        assertEquals(Option.of(new TagsMsg.Highlighted(LIGHT.tag())), TagsShown.selected(view, Option.of(LIGHT)));
        assertEquals(Option.none(), TagsShown.selected(view.withHighlighted(Option.of(LIGHT.tag())), Option.of(LIGHT)));
        assertEquals(Option.none(), TagsShown.selected(view, Option.none()));
    }

    @Test
    void theContentPanelShowsTheHighlightedTagWhileTheTabIsShown() {
        Model highlighted =
                SHOWN.withPart(TagsView.PART, SHOWN.part(TagsView.PART).withHighlighted(Option.of(ANNOTATED.tag())));

        Option<Shown> shown = new TagSource().shown(highlighted, Mirrored.BRANCHES);

        assertEquals(
                Option.of(new TagSource.Read(ANNOTATED)),
                shown.map(Shown::areas).map(areas -> areas.head().content()));
        assertEquals(
                Option.none(),
                new TagSource()
                        .shown(
                                highlighted.mapRepoView(
                                        view -> view.withTab(BranchesPanel.PANE, BranchesTab.LOCAL.id())),
                                Mirrored.BRANCHES));
        assertEquals(Option.none(), new TagSource().shown(highlighted, Mirrored.COMMITS));
    }

    @Test
    void anAnnotatedTagSaysWhoMadeItWhenAndItsMessage() {
        assertEquals(
                List.of(
                        "tag v2",
                        "Annotated tag by Ada, made 2h ago",
                        "commit " + COMMIT.value(),
                        "",
                        "    Release 2",
                        "",
                        "    With notes"),
                text(new TagBody(ANNOTATED, NOW)));
    }

    @Test
    void aLightweightTagSaysSoAndShowsItsCommitsSubject() {
        assertEquals(
                List.of(
                        "tag v1",
                        "Lightweight tag: a name for the commit, without a message of its own",
                        "commit " + COMMIT.value(),
                        "",
                        "    Fix it"),
                text(new TagBody(LIGHT, NOW)));
    }

    private static List<String> text(TagBody body) {
        return body.lines(Theme.SpanStyles.NONE).map(TagsShownTest::plain);
    }

    private static String plain(Line line) {
        return line.spans().stream().map(span -> span.content()).reduce("", String::concat);
    }
}
