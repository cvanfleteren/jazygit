package net.vanfleteren.jazygit.kernel.settings;

/**
 * How a diff is drawn: in which style, whether the rich view colours its code by its syntax (ADR 53), whether it
 * highlights the words that changed in a changed line, or only the line, and whether the unified rich view shows the
 * changed lines in pairs (ADR 83), or as git gives them, and whether it wraps a line wider than its area (ADR 223).
 */
public record DiffLook(DiffStyle style, boolean syntax, boolean words, boolean paired, boolean wrapped) {

    /**
     * A diff drawn as this says, but in {@code style}.
     */
    public DiffLook withStyle(DiffStyle style) {
        return new DiffLook(style, syntax, words, paired, wrapped);
    }

    /**
     * Whether a line wider than its area is wrapped: when asked for, in the unified rich view, as the split view does
     * not wrap the halves of its rows yet (ADR 223).
     */
    public boolean wraps() {
        return wrapped && style == DiffStyle.RICH;
    }
}
