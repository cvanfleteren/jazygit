package net.vanfleteren.jazygit.kernel.ui.widgets;

import static dev.tamboui.toolkit.Toolkit.list;
import static dev.tamboui.toolkit.Toolkit.row;
import static dev.tamboui.toolkit.Toolkit.text;

import dev.tamboui.layout.Constraint;
import dev.tamboui.style.Style;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.toolkit.elements.ListElement;
import dev.tamboui.toolkit.event.EventResult;
import dev.tamboui.tui.bindings.Actions;
import dev.tamboui.tui.event.KeyEvent;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.popup.ListCursor;
import net.vanfleteren.jazygit.kernel.state.popup.Popup;
import net.vanfleteren.jazygit.kernel.state.popup.PopupMsg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.toolkit.text.TextWidth;
import net.vanfleteren.jazygit.kernel.toolkit.theme.Theme;

/**
 * The standard popup to pick one of a list of rows that comes from the open popup, like the branches. A row is
 * picked with the arrow keys and Enter, or with its letter when it has one; Escape cancels. A row can have several
 * cells, shown in columns as wide as
 * their widest cell; a cell longer than its cap is cut, and when one of the highlighted row is, the row shows in
 * full in a box under the popup. When there are no rows, it can say so in a dimmed line, which cannot be picked.
 * {@code /} opens a {@link ListFilter}: then only the rows with a cell that contains it stay shown, and Escape
 * closes it instead of cancelling. A row can also hold a value the arrows to the sides step back and forth through,
 * as a setting with a few choices does. Whether the popup is open lives in the {@link Model}, as a popup of type
 * {@code P}, and so do the highlighted row and the filter, as its {@link ListCursor}.
 *
 * @param <P> the popup that makes this dialog show
 * @param <T> what a row stands for, which picking it sends
 */
public final class PickDialog<P extends Popup, T> implements PopupView {

    private static final String HINT = "dialog.hint.pickFilter";
    private static final String FILTERING_HINT = "dialog.hint.pickFiltering";
    // The columns between two cells of a row.
    private static final int GAP = 2;
    private final Spec<P, T> spec;
    private final Consumer<Msg> dispatch;
    private final ListElement<?> list;
    // Shown instead of the list when there are no rows: the same id, so it takes the focus and Escape the same
    // way, but its one line is not highlighted.
    private final Option<ListElement<?>> empty;
    // Shown instead of the list when no row contains the filter.
    private final ListElement<?> noMatches;
    private final FilterLine filter = new FilterLine();
    /**
     * @param dispatch receives the messages for the user's actions, on the render thread
     */
    public PickDialog(Spec<P, T> spec, Consumer<Msg> dispatch) {
        this.spec = spec;
        this.dispatch = dispatch;
        this.list = list().id(spec.id()).focusable().highlightSymbol("");
        this.empty = spec.emptyKey()
                .map(key -> list().id(spec.id())
                        .focusable()
                        .highlightSymbol("")
                        .highlightStyle(Style.EMPTY)
                        .elements(text(Messages.get(key)).addClass(Theme.Classes.DIM)));
        this.noMatches = list().id(spec.id())
                .focusable()
                .highlightSymbol("")
                .highlightStyle(Style.EMPTY)
                .elements(ListFilter.noMatches());
    }

    @Override
    public List<String> ids() {
        return List.of(spec.id());
    }

    /**
     * The popup, while the model has {@code P} open. It is as tall as its rows need, but no taller than the
     * screen, where the list scrolls.
     */
    @Override
    public Option<Element> render(Model model) {
        return model.popup(spec.popupType()).map(popup -> dialog(model, popup));
    }

    /**
     * The popup of {@code popup}: its rows, those the filter shows, with the details of the one highlighted.
     */
    private Element dialog(Model model, P popup) {
        List<Row<T>> all = spec.rows().apply(popup);
        FilteredCursor<Row<T>> view = FilteredCursor.of(typed -> shown(all, typed), row -> true, model.listCursor());
        List<Integer> widths = widths(all);
        list.elements(view.lines().map(row -> element(row, widths)).toJavaArray(StyledElement[]::new))
                .selected(view.selected());
        List.of(list, noMatches)
                .appendAll(empty)
                .forEach(element -> element.onKeyEvent(event -> handleKey(view, !all.isEmpty(), event))
                        .onMouseEvent(event -> ListKeys.wheel(
                                event,
                                view.selected(),
                                view.size(),
                                view::highlightable,
                                line -> moved(view.at(line)))));
        ListCursor cursor = model.listCursor();
        int width = widths.sum().intValue() + GAP * Math.max(0, widths.size() - 1);
        ListElement<?> rows =
                all.isEmpty() ? empty.getOrElse(list) : view.lines().isEmpty() ? noMatches : list;
        String hintKey = spec.hint().getOrElse(HINT);
        // Wide enough for the hint, which would wrap otherwise.
        int hint = Math.max(TextWidth.of(Messages.get(hintKey)), TextWidth.of(Messages.get(FILTERING_HINT)));
        Element frame = DialogFrame.withHint(
                        spec.title().apply(popup),
                        Math.max(DialogFrame.LIST_WIDTH, Math.max(width, hint) + DialogFrame.FRAME),
                        cursor.filter().isDefined() ? FILTERING_HINT : hintKey,
                        cursor.filter()
                                .map(typed -> List.of(
                                        filter.field(typed),
                                        new PasteTarget(
                                                rows.constraint(Constraint.fill()),
                                                spec.id(),
                                                event -> ListKeys.pasted(event, view, filter)
                                                        .flatMap(view::after)
                                                        .forEach(this::moved))))
                                .getOrElse(() -> List.of(rows.constraint(Constraint.fill()))))
                // The filter, the rows of the popup whatever the filter, the blank line and the hint, plus the
                // border.
                .length((cursor.filter().isDefined() ? 1 : 0) + Math.max(1, all.size()) + 2 + 2);
        return new WithDetails(
                frame, view.highlighted().flatMap(PickDialog::details), all.flatMap(PickDialog::details));
    }

    /**
     * The rows of {@code all} with a cell that contains {@code filter}.
     */
    private static <T> List<Row<T>> shown(List<Row<T>> all, Option<String> filter) {
        return all.filter(row -> row.cells().exists(cell -> ListFilter.matches(filter, cell.text())));
    }

    /**
     * How wide each column of {@code rows} is: as wide as its widest cell, once cut.
     */
    static List<Integer> widths(List<? extends Row<?>> rows) {
        int columns = rows.map(row -> row.shown().size()).max().getOrElse(0);
        return List.range(0, columns)
                .map(column -> rows.flatMap(
                                row -> row.shown().asPartialFunction().lift().apply(column))
                        .map(cell -> TextWidth.of(cell.shown()))
                        .max()
                        .getOrElse(0));
    }

    /**
     * The cells of {@code row} in full, one per line, when one of them is cut.
     */
    static Option<String> details(Row<?> row) {
        return Option.when(
                row.cells().exists(Cell::isCut),
                () -> row.cells()
                        .map(Cell::text)
                        .filter(text -> !text.isEmpty())
                        .mkString("\n"));
    }

    private static StyledElement<?> element(Row<?> row, List<Integer> widths) {
        List<Cell> cells = row.shown();
        if (cells.size() == 1) {
            return element(cells.head());
        }
        // In a row, the length of a cell is its width.
        return row(cells.<Integer, StyledElement<?>>zipWith(
                                widths, (cell, width) -> element(cell).length(width))
                        .toJavaArray(StyledElement[]::new))
                .spacing(GAP);
    }

    private static StyledElement<?> element(Cell cell) {
        StyledElement<?> text = text(cell.shown());
        return cell.cssClass().<StyledElement<?>>map(text::addClass).getOrElse(text);
    }

    /**
     * @param canFilter whether the popup has rows to filter
     */
    private EventResult handleKey(FilteredCursor<Row<T>> view, boolean canFilter, KeyEvent event) {
        return ListKeys.classify(event, view, canFilter, filter)
                .map(key -> switch (key) {
                    case ListKey.CursorKey cursorKey -> {
                        view.after(cursorKey).forEach(this::moved);
                        yield EventResult.HANDLED;
                    }
                    case ListKey.Cancel() -> send(spec.onCancel().get());
                    // Without rows, there is nothing to pick.
                    case ListKey.Confirm() ->
                        view.highlighted()
                                .map(row -> send(spec.onPick().apply(row.value())))
                                .getOrElse(EventResult.UNHANDLED);
                })
                // While the filter is open, the letters and the arrows to the sides are its own.
                .getOrElse(() -> view.cursor().filter().isDefined() ? EventResult.UNHANDLED : unlisted(view, event));
    }

    /**
     * What {@code event}, which is not a key of the list, does with the filter closed: Space switches the highlighted
     * row when the dialog has it so, a key of the dialog's own acts, on the highlighted row if it needs one, the
     * arrows to the sides step the row's value, and a letter highlights its row and picks it.
     */
    private EventResult unlisted(FilteredCursor<Row<T>> view, KeyEvent event) {
        Option<Row<T>> highlighted = view.highlighted();
        if (spec.spacePicks() && event.isChar(' ')) {
            return highlighted
                    .map(row -> send(spec.onPick().apply(row.spaced().getOrElse(row.value()))))
                    .getOrElse(EventResult.UNHANDLED);
        }
        Option<Msg> keyed = spec.keyed()
                .find(action -> event.isChar(action.key()))
                .flatMap(action -> action.msg().apply(highlighted.map(Row::value)));
        if (keyed.isDefined()) {
            return send(keyed.get());
        }
        boolean back = event.matches(Actions.MOVE_LEFT);
        if (back || event.matches(Actions.MOVE_RIGHT)) {
            return highlighted
                    .flatMap(Row::steps)
                    .map(steps -> send(spec.onPick().apply(back ? steps.back() : steps.forward())))
                    .getOrElse(EventResult.UNHANDLED);
        }
        // The letter highlights its row too, so that in a dialog that stays open the keys after it act on that row.
        return Option.of(view.lines().indexWhere(row -> row.key().exists(event::isChar)))
                .filter(line -> line >= 0)
                .map(line -> {
                    moved(view.at(line));
                    return send(spec.onPick().apply(view.lines().get(line).value()));
                })
                .getOrElse(EventResult.UNHANDLED);
    }

    private EventResult send(Msg msg) {
        dispatch.accept(msg);
        return EventResult.HANDLED;
    }

    private void moved(ListCursor cursor) {
        dispatch.accept(new PopupMsg.ListCursorChanged(cursor));
    }

    /**
     * A row to pick.
     *
     * @param value  what picking it sends
     * @param cells  what it shows, one per column
     * @param key    the letter that picks it at once, as an option of a {@link ChoiceDialog} is chosen, shown before
     *               its cells; none for a row picked only with the arrows and Enter
     * @param spaced what Space sends instead of {@code value}, in a dialog Space picks in, if anything else
     * @param steps  what the arrows to the sides send, for a row that holds a value they step through; none for a row
     *               they do nothing on
     */
    public record Row<T>(T value, List<Cell> cells, Option<Character> key, Option<T> spaced, Option<Steps<T>> steps) {

        /**
         * A row picked with the arrows and Enter only.
         */
        public Row(T value, List<Cell> cells) {
            this(value, cells, Option.none());
        }

        /**
         * A row picked with the arrows and Enter, and with {@code key} if it has one.
         */
        public Row(T value, List<Cell> cells, Option<Character> key) {
            this(value, cells, key, Option.none(), Option.none());
        }

        /**
         * A row showing just {@code name}, which picking it sends.
         */
        public static Row<String> of(String name) {
            return new Row<>(name, List.of(Cell.of(name)));
        }

        /**
         * This row, picked at once with {@code letter}.
         */
        public Row<T> withKey(char letter) {
            return new Row<>(value, cells, Option.of(letter), spaced, steps);
        }

        /**
         * This row, sending {@code onSpace} for Space instead of what Enter sends.
         */
        public Row<T> withSpace(T onSpace) {
            return new Row<>(value, cells, key, Option.of(onSpace), steps);
        }

        /**
         * This row, holding a value that the arrow to the left steps back, sending {@code back}, and the one to the
         * right forth, sending {@code forward}.
         */
        public Row<T> withSteps(T back, T forward) {
            return new Row<>(value, cells, key, spaced, Option.of(new Steps<>(back, forward)));
        }

        /**
         * What it shows: its letter, when it has one, and then its cells.
         */
        List<Cell> shown() {
            return key.map(letter -> Cell.of("(" + letter + ")")).toList().appendAll(cells);
        }
    }

    /**
     * What the arrows to the sides send on a row that holds a value they step through.
     *
     * @param back    what the arrow to the left sends
     * @param forward what the arrow to the right sends
     */
    public record Steps<T>(T back, T forward) {}

    /**
     * A key of the dialog's own, as one that deletes the highlighted row.
     *
     * @param key the character that does it
     * @param msg what it sends, given what the highlighted row stands for, if a row is highlighted; nothing when it
     *            does nothing then
     */
    public record Keyed<T>(char key, Function<Option<T>, Option<Msg>> msg) {}

    /**
     * A cell of a row.
     *
     * @param cssClass the class it is drawn with, if any
     * @param cap      the columns it shows at most, if any; past those it is cut
     */
    public record Cell(String text, Option<String> cssClass, Option<Integer> cap) {

        public static Cell of(String text) {
            return new Cell(text, Option.none(), Option.none());
        }

        public static Cell styled(String text, String cssClass) {
            return new Cell(text, Option.of(cssClass), Option.none());
        }

        /**
         * This cell, cut past {@code cap} columns.
         */
        public Cell capped(int cap) {
            return new Cell(text, cssClass, Option.of(cap));
        }

        boolean isCut() {
            return cap.exists(max -> TextWidth.of(text) > max);
        }

        /**
         * The text as shown: when it is cut, it ends in an ellipsis within the cap.
         */
        String shown() {
            return isCut() ? TextWidth.cut(text, cap.get()) : text;
        }
    }

    /**
     * What the dialog shows and sends.
     *
     * @param id        the id of the list, which takes the focus while the dialog is open
     * @param popupType the popup that makes the dialog show
     * @param title     the title, from the popup
     * @param rows      the rows to pick from, from the popup
     * @param onPick    the message for picking a row, from what it stands for
     * @param onCancel  the message for cancelling, by Escape; by default a {@link PopupMsg.Dismissed}
     * @param emptyKey  the message key of the line shown when there are no rows to pick, if any
     * @param spacePicks whether Space picks the highlighted row too, as in a list whose rows are switched on and off
     *                   in place, while the filter is closed
     * @param hint       the message key of the hint under the rows while the filter is closed, if not the usual one
     * @param keyed      the dialog's own keys, as one that deletes the highlighted row, while the filter is closed
     */
    public record Spec<P extends Popup, T>(
            String id,
            Class<P> popupType,
            Function<P, String> title,
            Function<P, List<Row<T>>> rows,
            Function<T, Msg> onPick,
            Supplier<Msg> onCancel,
            Option<String> emptyKey,
            boolean spacePicks,
            Option<String> hint,
            List<Keyed<T>> keyed) {

        /**
         * A dialog whose rows Enter picks, and their letters, but not Space.
         */
        public Spec(
                String id,
                Class<P> popupType,
                Function<P, String> title,
                Function<P, List<Row<T>>> rows,
                Function<T, Msg> onPick,
                Supplier<Msg> onCancel,
                Option<String> emptyKey) {
            this(id, popupType, title, rows, onPick, onCancel, emptyKey, false, Option.none(), List.empty());
        }

        /**
         * A dialog which Escape only closes (ADR 38).
         */
        public Spec(
                String id,
                Class<P> popupType,
                Function<P, String> title,
                Function<P, List<Row<T>>> rows,
                Function<T, Msg> onPick,
                Option<String> emptyKey) {
            this(id, popupType, title, rows, onPick, () -> new PopupMsg.Dismissed(popupType), emptyKey);
        }

        /**
         * A dialog which Escape only closes, that shows no line when there are no rows to pick.
         */
        public Spec(
                String id,
                Class<P> popupType,
                Function<P, String> title,
                Function<P, List<Row<T>>> rows,
                Function<T, Msg> onPick) {
            this(id, popupType, title, rows, onPick, Option.none());
        }

        /**
         * This dialog, sending {@code onCancel} for Escape, for a popup that does more than close then.
         */
        public Spec<P, T> cancelledBy(Supplier<Msg> onCancel) {
            return new Spec<>(id, popupType, title, rows, onPick, onCancel, emptyKey, spacePicks, hint, keyed);
        }

        /**
         * This dialog, whose highlighted row Space picks too.
         */
        public Spec<P, T> pickedBySpace() {
            return new Spec<>(id, popupType, title, rows, onPick, onCancel, emptyKey, true, hint, keyed);
        }

        /**
         * This dialog, with the hint of the message key {@code key} under its rows while the filter is closed.
         */
        public Spec<P, T> hintedBy(String key) {
            return new Spec<>(
                    id, popupType, title, rows, onPick, onCancel, emptyKey, spacePicks, Option.of(key), keyed);
        }

        /**
         * This dialog, with {@code keyed} as keys of its own besides.
         */
        @SafeVarargs
        public final Spec<P, T> withKeys(Keyed<T>... keyed) {
            return new Spec<>(
                    id,
                    popupType,
                    title,
                    rows,
                    onPick,
                    onCancel,
                    emptyKey,
                    spacePicks,
                    hint,
                    this.keyed.appendAll(List.of(keyed)));
        }
    }
}
