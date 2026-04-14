package com.poker.engine.game;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central registry of all supported game variants.
 *
 * <p>Variants are keyed by a stable string identifier used in REST requests,
 * database persistence, and room configuration.
 *
 * <table>
 * <caption>Available variants</caption>
 * <tr><th>Key</th><th>Name</th><th>Hole cards</th><th>Betting</th><th>Hi-Lo</th><th>Max players</th></tr>
 * <tr><td>TEXAS_HOLDEM</td><td>Texas Hold'em</td><td>2</td><td>No-limit</td><td>No</td><td>10</td></tr>
 * <tr><td>OMAHA</td><td>Omaha</td><td>4</td><td>Pot-limit</td><td>No</td><td>10</td></tr>
 * <tr><td>OMAHA_5</td><td>Omaha 5</td><td>5</td><td>Pot-limit</td><td>No</td><td>8</td></tr>
 * <tr><td>OMAHA_6</td><td>Omaha 6</td><td>6</td><td>Pot-limit</td><td>No</td><td>7</td></tr>
 * <tr><td>OMAHA_HILO</td><td>Omaha Hi-Lo</td><td>4</td><td>Pot-limit</td><td>Yes</td><td>10</td></tr>
 * <tr><td>OMAHA_5_HILO</td><td>Omaha 5 Hi-Lo</td><td>5</td><td>Pot-limit</td><td>Yes</td><td>8</td></tr>
 * <tr><td>OMAHA_6_HILO</td><td>Omaha 6 Hi-Lo</td><td>6</td><td>Pot-limit</td><td>Yes</td><td>7</td></tr>
 * <tr><td>STAR</td><td>Star</td><td>4</td><td>Pot-limit</td><td>No</td><td>10</td></tr>
 * </table>
 */
public final class VariantRegistry {

    private static final Map<String, GameVariant> VARIANTS;

    static {
        // LinkedHashMap preserves insertion order for the available-variants list.
        Map<String, GameVariant> m = new LinkedHashMap<>();
        m.put("TEXAS_HOLDEM",  new TexasHoldemVariant());
        m.put("OMAHA",         new OmahaVariant(4, false));
        m.put("OMAHA_5",       new OmahaVariant(5, false));
        m.put("OMAHA_6",       new OmahaVariant(6, false));
        m.put("OMAHA_HILO",    new OmahaVariant(4, true));
        m.put("OMAHA_5_HILO",  new OmahaVariant(5, true));
        m.put("OMAHA_6_HILO",  new OmahaVariant(6, true));
        m.put("STAR",          new StarVariant(4));
        VARIANTS = Collections.unmodifiableMap(m);
    }

    private VariantRegistry() {}

    /**
     * Returns the variant for the given key.
     *
     * @throws IllegalArgumentException if the key is unknown
     */
    public static GameVariant get(String key) {
        GameVariant v = VARIANTS.get(key);
        if (v == null) {
            throw new IllegalArgumentException(
                    "Unknown variant: '" + key + "'. Available: " + VARIANTS.keySet());
        }
        return v;
    }

    /** Returns all variant keys in display order. */
    public static List<String> availableKeys() {
        return List.copyOf(VARIANTS.keySet());
    }

    /** Returns {@code true} if the key identifies a known variant. */
    public static boolean isValid(String key) {
        return VARIANTS.containsKey(key);
    }
}
