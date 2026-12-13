package net.kccricket.kcmclib.update;

import java.math.BigInteger;

/**
 * Pure, plugin-agnostic dotted-version comparison. No Bukkit dependency — unit-testable
 * standalone.
 */
public final class Versions {

    private Versions() {
    }

    /**
     * Compare two dotted version strings numerically. A pre-release suffix (anything after a
     * {@code -}) sorts before the same base version. Returns &gt;0 if {@code a} is newer than
     * {@code b}, &lt;0 if older, 0 if equal. Tolerates a leading {@code v} and ignores
     * {@code +build} metadata.
     */
    public static int compare(String a, String b) {
        String[] aSplit = splitVersion(a);
        String[] bSplit = splitVersion(b);

        int cmp = compareNumeric(aSplit[0], bSplit[0]);
        if (cmp != 0) return cmp;

        // Equal base versions: a release (no suffix) is newer than a pre-release.
        boolean aPre = !aSplit[1].isEmpty();
        boolean bPre = !bSplit[1].isEmpty();
        if (aPre != bPre) return aPre ? -1 : 1;
        return comparePreRelease(aSplit[1], bSplit[1]);
    }

    /** Dot-separated identifiers, compared numerically when both are numbers (semver rule 11). */
    private static int comparePreRelease(String a, String b) {
        String[] aIds = a.split("\\.");
        String[] bIds = b.split("\\.");
        for (int i = 0; i < Math.min(aIds.length, bIds.length); i++) {
            boolean aNum = aIds[i].matches("\\d+");
            boolean bNum = bIds[i].matches("\\d+");
            int cmp;
            if (aNum && bNum) cmp = new BigInteger(aIds[i]).compareTo(new BigInteger(bIds[i]));
            else if (aNum != bNum) cmp = aNum ? -1 : 1;
            else cmp = aIds[i].compareTo(bIds[i]);
            if (cmp != 0) return cmp;
        }
        return Integer.compare(aIds.length, bIds.length);
    }

    /** Returns [base, preReleaseSuffix]; suffix is "" when there is none. */
    static String[] splitVersion(String v) {
        String stripped = v.startsWith("v") || v.startsWith("V") ? v.substring(1) : v;
        int plus = stripped.indexOf('+');
        if (plus >= 0) stripped = stripped.substring(0, plus); // build metadata never affects precedence
        int dash = stripped.indexOf('-');
        if (dash < 0) return new String[]{stripped, ""};
        return new String[]{stripped.substring(0, dash), stripped.substring(dash + 1)};
    }

    static int compareNumeric(String a, String b) {
        String[] aParts = a.split("\\.");
        String[] bParts = b.split("\\.");
        int len = Math.max(aParts.length, bParts.length);
        for (int i = 0; i < len; i++) {
            int aVal = i < aParts.length ? parse(aParts[i]) : 0;
            int bVal = i < bParts.length ? parse(bParts[i]) : 0;
            if (aVal != bVal) return Integer.compare(aVal, bVal);
        }
        return 0;
    }

    static int parse(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
