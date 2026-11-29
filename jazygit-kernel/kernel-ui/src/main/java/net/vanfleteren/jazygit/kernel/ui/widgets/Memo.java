package net.vanfleteren.jazygit.kernel.ui.widgets;

import io.vavr.control.Option;
import java.util.function.Function;

/**
 * The value last computed from a key, given again while the key stays equal: for what a pane would otherwise work out
 * anew on every render of the same model. The value given again is the same instance, so a list that is shown a value
 * keeps what it built from it.
 */
public final class Memo<K, V> {

    private Option<Computed<K, V>> last = Option.none();

    /**
     * The value computed from {@code key}: the one computed last, if that was from a key equal to it.
     */
    public V get(K key, Function<? super K, ? extends V> compute) {
        // The key given is kept, also when it is equal to the last one: the next one is most likely that same
        // instance, which is compared at once.
        Computed<K, V> kept = last.filter(previous -> previous.key().equals(key))
                .map(previous -> new Computed<K, V>(key, previous.value()))
                .getOrElse(() -> new Computed<>(key, compute.apply(key)));
        last = Option.of(kept);
        return kept.value();
    }

    /**
     * A value, and the key it was computed from.
     */
    private record Computed<K, V>(K key, V value) {}
}
