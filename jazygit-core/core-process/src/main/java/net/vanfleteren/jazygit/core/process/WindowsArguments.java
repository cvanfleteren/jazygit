package net.vanfleteren.jazygit.core.process;

import io.vavr.collection.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The arguments of a command line as Java must be handed them on Windows for the program to get them unchanged.
 *
 * <p>Windows hands a program one command line, which the program splits into its arguments again, by the rules of the
 * C runtime: a {@code "} starts or ends quoting, {@code \"} is a {@code "}, and backslashes before a {@code "} are
 * halved. Java joins the arguments into that line, by default without escaping anything: it only puts an argument
 * with a blank in quotes, and doubles the backslashes at its end. A {@code "} inside an argument then ends the quoting
 * or starts some, and the program gets other arguments: {@code git commit -m 'Fix "x" now'} would commit
 * {@code Fix x now}. So each {@code "} is escaped here, and the backslashes before it doubled, which is what Java leaves
 * out. An argument without a {@code "} is left as it is.
 *
 * <p>That is how programs built with the C runtime of Windows read their command line, as git does. Programs of
 * Cygwin or MSYS, as the {@code sh} of Git for Windows, read it by rules of their own.
 */
final class WindowsArguments {

    // A quote and the backslashes before it.
    private static final Pattern QUOTE = Pattern.compile("(\\\\*)\"");

    private WindowsArguments() {}

    /**
     * {@code commandLine} with all but its program escaped as {@link #escaped(String)} does.
     */
    static List<String> of(List<String> commandLine) {
        return commandLine.isEmpty()
                ? commandLine
                : commandLine.tail().map(WindowsArguments::escaped).prepend(commandLine.head());
    }

    /**
     * {@code argument} with each {@code "} as {@code \"}, and the backslashes before it doubled.
     */
    static String escaped(String argument) {
        return QUOTE.matcher(argument)
                .replaceAll(found -> Matcher.quoteReplacement(found.group(1).repeat(2) + "\\\""));
    }
}
