package net.vanfleteren.jazygit.kernel.content;

import static dev.tamboui.toolkit.Toolkit.*;

import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.element.StyledElement;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.control.Option;
import java.time.ZoneId;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.kernel.state.AreaId;
import net.vanfleteren.jazygit.kernel.state.Focus;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.PaneId;
import net.vanfleteren.jazygit.kernel.state.diff.DiffStops;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;
import net.vanfleteren.jazygit.kernel.ui.content.Body;
import net.vanfleteren.jazygit.kernel.ui.content.ContentArea;
import net.vanfleteren.jazygit.kernel.ui.content.ContentSources;
import net.vanfleteren.jazygit.kernel.ui.content.DrawContext;
import net.vanfleteren.jazygit.kernel.ui.content.Drawn;
import net.vanfleteren.jazygit.kernel.ui.content.Shown;
import net.vanfleteren.jazygit.kernel.ui.content.Tone;

/**
 * The right-hand content panel: it draws what {@link ContentView} says it shows, each body drawing itself, and keeps
 * an area that scrolls through it ({@link ScrollArea}) for each area the sources declare (ADR 154).
 */
public final class ContentPanel {

    private final ContentSources sources;
    private final Theme.SpanStyles styles;
    // The scrollable areas the sources declare, by their ids. Where they are scrolled to lives in the model; the
    // elements are kept between renders as they also lay out the text for the scrollbar. Only used from the render
    // thread.
    private final Map<AreaId, ScrollArea> areas;

    /**
     * @param styles          how the diffs and the log are colored
     * @param leaveScrollArea called when Escape, or Left at the left edge of an area, is pressed; gives the focus
     *                        back to the pane if an area had it, and says whether it did
     */
    public ContentPanel(Theme.SpanStyles styles, BooleanSupplier leaveScrollArea) {
        this(styles, leaveScrollArea, id -> {});
    }

    /**
     * @param focus called with a focusable area that is clicked, to give it the focus
     */
    public ContentPanel(Theme.SpanStyles styles, BooleanSupplier leaveScrollArea, Consumer<Focus> focus) {
        this(styles, leaveScrollArea, focus, msg -> {});
    }

    /**
     * @param dispatch receives where the user scrolled an area to, on the render thread
     */
    public ContentPanel(
            Theme.SpanStyles styles, BooleanSupplier leaveScrollArea, Consumer<Focus> focus, Consumer<Msg> dispatch) {
        this(ContentSources.standard(), styles, leaveScrollArea, focus, dispatch);
    }

    /**
     * @param sources what the content panel shows, and the areas it shows it in: the app gives
     *                {@link ContentSources#standard()}, a test the sources it tests
     */
    public ContentPanel(
            ContentSources sources,
            Theme.SpanStyles styles,
            BooleanSupplier leaveScrollArea,
            Consumer<Focus> focus,
            Consumer<Msg> dispatch) {
        this.sources = sources;
        this.styles = styles;
        areas = sources.areas()
                .toLinkedMap(
                        ContentArea::id,
                        area -> new ScrollArea(area, AreaTool.standard(), leaveScrollArea, focus, dispatch));
    }

    /**
     * The sources of what this shows, which declare its areas.
     */
    public ContentSources sources() {
        return sources;
    }

    /**
     * What this shows next to the pane that has the focus, {@code focus}, as far as a step of {@code J} or {@code K}
     * past a file the diff filters hide all of needs it (ADR 144), as {@link ContentView#filtered} says.
     */
    public ContentView.Filtered filtered(Model model, Option<Focus> focus) {
        return ContentView.filtered(model, focus, sources);
    }

    /**
     * The pane that gets the focus back when Escape, or Left at its left edge, is pressed in the area {@code focus},
     * if that is an area: the pane whose highlighted row it shows.
     */
    public Option<PaneId> paneOfArea(Model model, Focus focus) {
        return focus instanceof AreaId area ? sources.area(area).map(shown -> shown.pane(model)) : Option.none();
    }

    /**
     * The area that shows what the pane {@code pane} has highlighted, to move the focus into: the staged diff if it
     * shows anything, else the unstaged one, the commit or the log; none while it shows nothing, or only a note, which
     * the focus is not moved into (ADR 117).
     */
    public Option<AreaId> areaOfPane(Model model, PaneId pane) {
        return shownOf(model, pane).find(area -> !area.equals(FileNote.AREA)).map(ContentArea::id);
    }

    /**
     * The area to give the focus to when the area {@code focus} has it but no longer shows: the area that shows what
     * the same pane has highlighted now, as the unstaged diff of a file in place of the staged one of the file
     * highlighted before, or a note in place of a diff (ADR 117). None while the area still shows, or nothing takes its
     * place, or {@code focus} is not an area.
     */
    public Option<AreaId> replacing(Model model, Focus focus) {
        return paneOfArea(model, focus)
                .filter(pane -> !shownOf(model, pane).exists(area -> area.id().equals(focus)))
                .flatMap(pane -> shownOf(model, pane).headOption())
                .map(ContentArea::id);
    }

    /**
     * The areas that show what the pane {@code pane} has highlighted, top to bottom.
     */
    private List<ContentArea> shownOf(Model model, PaneId pane) {
        return ContentView.of(model, Option.of(pane), sources)
                .areas()
                .map(Shown.Area::area)
                .filter(area -> area.pane(model).equals(pane));
    }

    /**
     * What goes with the pane that has the focus, {@code focus}, as {@link #render(Model, Option)} says.
     */
    public StyledElement<?> render(Model model, Focus focus) {
        return render(model, Option.of(focus));
    }

    /**
     * What goes with the pane that has the focus, {@code focus}; while a popup has it, what goes with the pane the
     * popup was opened from. That holds also in the frame a popup closes in, as it still has the focus until the focus
     * is given back. Nothing has the focus before the first frame.
     */
    public StyledElement<?> render(Model model, Option<Focus> focus) {
        tabbableWhileIn(focus, model);
        return column(element(ContentView.of(model, focus, sources), model, focus));
    }

    /**
     * How {@code shown} is drawn: a message in a panel, or the areas, where the model has them scrolled to.
     */
    private Element element(Shown shown, Model model, Option<Focus> focus) {
        return switch (shown) {
            case Shown.Message(String title, String content, Tone tone) ->
                panel(
                                title,
                                switch (tone) {
                                    case DIM -> text(content).addClass(Theme.Classes.DIM);
                                    case ERROR -> text(content).addClass(Theme.Classes.ERROR);
                                })
                        .fill();
            case Shown.Area area -> area(area.area()).show(model, focus, area, this::bodyDrawn, styles);
            case Shown.Stacked(List<Shown.Area> stacked) ->
                column(stacked.<Element>map(area -> element(area, model, focus)).toJavaArray(Element[]::new))
                        .fill();
        };
    }

    /**
     * {@code body}, styled, with the stops of the cursor of a rich diff (ADR 60), the lines of {@code asGiven}, the
     * hunk a range is open in, as git gives them (ADR 83), and a version of a file rendered {@code width} columns wide
     * (ADR 103). Only the diff of a pull request's files has ranges.
     */
    Drawn bodyDrawn(Body body, Option<DiffStops.HunkAt> asGiven, int width) {
        return body.draw(new DrawContext(styles, ZoneId.systemDefault(), asGiven, width));
    }

    /**
     * Lets Tab move between the areas only while one of them, {@code focus}, has the focus, or had it
     * before a popup took it: the area then takes the focus back when the popup closes, as from the popup of a review
     * comment (ADR 60).
     */
    private void tabbableWhileIn(Option<Focus> focus, Model model) {
        boolean inContent =
                focus.exists(AreaId.class::isInstance) || model.shownPane().exists(AreaId.class::isInstance);
        areas.values().forEach(area -> area.tabbable(inContent));
    }

    /**
     * The element that draws {@code area}, which the source that shows it declares.
     */
    private ScrollArea area(ContentArea area) {
        return areas.apply(area.id());
    }
}
