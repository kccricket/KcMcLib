package net.kccricket.kcmclib.migration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StoreTest {

    @Test
    void pdcStoreGettersTolerateTypeMismatch() {
        org.mockbukkit.mockbukkit.MockBukkit.mock();
        try {
            var plugin = org.mockbukkit.mockbukkit.MockBukkit.createMockPlugin("StoreTest");
            // Behaves like CraftBukkit's PDC on a mismatch: has(key, type) is false, get() throws.
            // MockBukkit's own PDC returns null instead, so it cannot show this.
            var pdc = org.mockito.Mockito.mock(org.bukkit.persistence.PersistentDataContainer.class);
            org.mockito.Mockito.when(pdc.get(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                    .thenThrow(new IllegalArgumentException("type mismatch"));
            Store store = new Store.PdcStore(pdc, plugin);

            assertNull(store.getString("leaf"));
            assertNull(store.getBoolean("leaf"));
        } finally {
            org.mockbukkit.mockbukkit.MockBukkit.unmock();
        }
    }
}
