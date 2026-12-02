package net.vanfleteren.jazygit.core.process;

/**
 * The system jazygit runs on, where it starts programs differently.
 */
final class Platform {

    private Platform() {}

    /**
     * Whether jazygit runs on Windows, as {@code os.name} says.
     */
    static boolean windows() {
        return System.getProperty("os.name", "").startsWith("Windows");
    }
}
