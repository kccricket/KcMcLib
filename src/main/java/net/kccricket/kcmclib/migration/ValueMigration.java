package net.kccricket.kcmclib.migration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * An immutable old&rarr;new remapping for a single string-valued setting, used to migrate values that
 * were renamed between plugin versions (for example a click-method enum constant
 * {@code DOUBLE} becoming {@code DOUBLE_CLICK}).
 * <p>
 * Renamed settings are modelled as ordered <em>lineages</em> via {@link #builder()}:
 * {@code rename(old).to(next).to(newer)…}. The last token in a lineage is the current canonical
 * value; every earlier token is a historical alias that maps <em>directly</em> to it. Because the
 * lineage collapses to a single {@code alias → canonical} map, any value ever stored converges in a
 * single {@link #migrate} pass — there is no ordering dependence or cycle risk — and extending a
 * lineage is a pure append ({@code .to("X")}) that leaves earlier hops untouched.
 * <p>
 * Lookups are case-insensitive. Tokens with no rule — including {@code null} — are returned
 * unchanged, so a migration can be applied safely to any stored value without first checking
 * whether it is legacy.
 */
public final class ValueMigration {

    private final Map<String, String> remap; // keys upper-cased

    private ValueMigration(Map<String, String> remap) {
        this.remap = remap;
    }

    /**
     * @return the canonical token for {@code stored}, or {@code stored} unchanged (including
     *         {@code null}) when no rule applies.
     */
    public String migrate(String stored) {
        if (stored == null) {
            return null;
        }
        return remap.getOrDefault(stored.toUpperCase(Locale.ROOT), stored);
    }

    /** @return a new {@link Builder} for declaring renamed-setting lineages. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Fluent builder for one or more renamed-setting lineages. Each lineage is started with
     * {@link #rename(String)} and extended with {@link #to(String)}; for a path
     * {@code [t0…tn]} every earlier token {@code ti} (i &lt; n) maps directly to the canonical
     * last token {@code tn}.
     */
    public static final class Builder {
        private final Map<String, String> remap = new HashMap<>();
        private List<String> current; // the in-progress lineage path

        private Builder() {
        }

        /**
         * Flushes any in-progress lineage and starts a new one seeded with {@code from}.
         */
        public Builder rename(String from) {
            flush();
            current = new ArrayList<>();
            current.add(from);
            return this;
        }

        /**
         * Appends {@code next} to the current lineage.
         *
         * @throws IllegalStateException if no {@link #rename(String)} has started a lineage
         */
        public Builder to(String next) {
            if (current == null) {
                throw new IllegalStateException("to() called before rename()");
            }
            current.add(next);
            return this;
        }

        /**
         * Flushes the final lineage and builds the immutable migration.
         *
         * @throws IllegalStateException if a token is declared as an alias twice, or if one lineage
         *         ends on a token that another renames (which includes rename loops)
         *
         * <p>The duplicate-alias guard in {@link #flush()} compares raw-case tokens, but lookups are
         * case-insensitive ({@link #migrate}), so two aliases from different lineages that only
         * differ by case would otherwise silently collide once folded to upper-case here instead of
         * being rejected. Re-check for that collision at fold time.
         */
        public ValueMigration build() {
            flush();
            Map<String, String> upper = new HashMap<>(remap.size());
            remap.forEach((legacy, canonical) -> {
                String key = legacy.toUpperCase(Locale.ROOT);
                if (upper.put(key, canonical) != null) {
                    throw new IllegalStateException("Token declared as an alias twice: " + legacy);
                }
            });
            // migrate() does a single lookup, so no lineage may end on a token that another one
            // renames away. A token mapping to itself (a capitalization-only rename) is fine.
            upper.forEach((alias, canonical) -> {
                String next = upper.get(canonical.toUpperCase(Locale.ROOT));
                if (next != null && !next.equals(canonical)) {
                    throw new IllegalStateException("'" + canonical + "' is renamed again to '" + next
                            + "'; declare a single lineage with to() instead");
                }
            });
            return new ValueMigration(Map.copyOf(upper));
        }

        private void flush() {
            if (current == null) {
                return;
            }
            String canonical = current.get(current.size() - 1);
            for (int i = 0; i < current.size() - 1; i++) {
                String alias = current.get(i);
                if (remap.put(alias, canonical) != null) {
                    throw new IllegalStateException("Token declared as an alias twice: " + alias);
                }
            }
            current = null;
        }
    }
}
