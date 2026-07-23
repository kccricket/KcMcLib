package net.kccricket.kcmclib.security;

import net.kccricket.kcmclib.logging.Log;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.Permissible;

/** Generic, plugin-agnostic permission-check helpers with debug logging. */
public final class Permissions {

    private Permissions() {
    }

    /**
     * Returns {@code true} only when {@code node} is explicitly attached to {@code who} AND
     * grants the permission. Uses {@code isPermissionSet} before {@code hasPermission} to avoid
     * Bukkit's {@link org.bukkit.permissions.PermissionDefault#OP} trap: undeclared nodes return
     * {@code true} for OPs via {@code hasPermission} alone, so we guard with {@code isPermissionSet}
     * first to ensure only explicitly-granted nodes trigger the check.
     */
    public static boolean isExplicitlyGranted(Permissible who, String node) {
        return who.isPermissionSet(node) && who.hasPermission(node);
    }

    /**
     * Check if the sender has the specified permission node.
     *
     * @param sender Command sender (player or console) to check
     * @param node   Node to check for
     * @return true if the sender has the permission node, false otherwise
     */
    public static boolean isAllowedTo(CommandSender sender, String node) {
        if (sender == null) {
            return true;
        }
        boolean allowed = sender.hasPermission(node);
        Log.debug("Permission check: player=" + sender.getName() + ", node=" + node
                + ", allowed=" + allowed);
        return allowed;
    }
}
