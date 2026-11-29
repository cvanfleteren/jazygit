package net.vanfleteren.jazygit.kernel.settings;

/**
 * A program the user set, with the letter that chooses it in a menu ({@link Programs#lettered}).
 *
 * @param letter  its shortcut, or else a letter no shortcut takes
 * @param program the program
 */
public record Lettered<P extends Program>(char letter, P program) {}
