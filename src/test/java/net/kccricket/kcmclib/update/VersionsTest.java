package net.kccricket.kcmclib.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unit tests for the pure version-comparison logic (no Bukkit required). */
class VersionsTest {

    @Test
    void newerPatchIsGreater() {
        assertTrue(Versions.compare("1.2.0", "1.1.1") > 0);
        assertTrue(Versions.compare("1.1.1", "1.2.0") < 0);
    }

    @Test
    void equalVersionsCompareZero() {
        assertEquals(0, Versions.compare("1.2.3", "1.2.3"));
    }

    @Test
    void releaseIsNewerThanPreRelease() {
        assertTrue(Versions.compare("1.2.0", "1.2.0-beta.1") > 0);
        assertTrue(Versions.compare("1.2.0-beta.1", "1.2.0") < 0);
    }

    @Test
    void leadingVIsTolerated() {
        assertEquals(0, Versions.compare("v1.2.0", "1.2.0"));
        assertTrue(Versions.compare("v1.3.0", "1.2.0") > 0);
    }

    @Test
    void shorterVersionTreatedAsZeroPadded() {
        assertEquals(0, Versions.compare("1.2", "1.2.0"));
        assertTrue(Versions.compare("1.2.1", "1.2") > 0);
    }

    @Test
    void buildMetadataDoesNotAffectPrecedence() {
        assertTrue(Versions.compare("1.2.1+mc26", "1.2.0+mc26") > 0);
        assertEquals(0, Versions.compare("1.2.3+mc1.21", "1.2.3"));
    }

    @Test
    void numericPreReleaseIdentifiersCompareAsNumbers() {
        assertTrue(Versions.compare("1.0.0-rc.10", "1.0.0-rc.9") > 0);
        assertTrue(Versions.compare("1.0.0-rc", "1.0.0-rc.1") < 0);
    }
}
