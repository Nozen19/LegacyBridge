package dev.legacybridge;

import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Checks that the installed Via plugins belong together. */
final class ViaCheck {
    private ViaCheck() {
    }

    static void run(Logger logger) {
        int via = major("ViaVersion");
        int backwards = major("ViaBackwards");
        int rewind = major("ViaRewind");
        if (via >= 5 && LegacyBridgePlugin.javaMajor() < 17 && !isJava8Build("ViaVersion")) {
            logger.warning("ViaVersion " + version("ViaVersion") + " needs Java 17 or newer, this server runs Java "
                    + LegacyBridgePlugin.javaMajor() + ". Use ViaVersion/ViaBackwards 4.x and ViaRewind 3.x, or the Java 8 compatible builds of 5.x, or update Java.");
        }
        if (via > 0 && backwards > 0 && via != backwards) {
            logger.warning("ViaVersion " + version("ViaVersion") + " and ViaBackwards " + version("ViaBackwards")
                    + " do not belong together (major versions differ); ViaBackwards will fail with NoSuchMethodError. Install matching versions.");
        }
        if (via > 0 && rewind > 0 && via - 1 != rewind) {
            logger.warning("ViaVersion " + version("ViaVersion") + " and ViaRewind " + version("ViaRewind")
                    + " do not belong together: ViaVersion 5.x goes with ViaRewind 4.x, ViaVersion 4.x with ViaRewind 3.x.");
        }
    }

    /** True when the installed plugin jar was compiled for Java 8 (ViaVersion's Java 8 builds). */
    private static boolean isJava8Build(String name) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(name);
        if (plugin == null) {
            return false;
        }
        String resource = name.equals("ViaVersion")
                ? "com/viaversion/viaversion/api/ViaManager.class"
                : "com/viaversion/" + name.toLowerCase(java.util.Locale.ROOT) + "/" + name + "Plugin.class";
        try (java.io.InputStream in = plugin.getClass().getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                return false;
            }
            byte[] header = new byte[8];
            int read = 0;
            while (read < 8) {
                int n = in.read(header, read, 8 - read);
                if (n < 0) {
                    return false;
                }
                read += n;
            }
            int major = (header[6] & 0xFF) << 8 | (header[7] & 0xFF);
            return major <= 52;
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
    }

    private static String version(String name) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(name);
        return plugin == null ? "-" : plugin.getDescription().getVersion();
    }

    private static int major(String name) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(name);
        if (plugin == null) {
            return -1;
        }
        String version = plugin.getDescription().getVersion();
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < version.length() && Character.isDigit(version.charAt(i)); i++) {
            digits.append(version.charAt(i));
        }
        try {
            return digits.length() == 0 ? -1 : Integer.parseInt(digits.toString());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Returns true when the server runs Minecraft 1.8.x. */
    static boolean is18Server() {
        try {
            String bukkit = Bukkit.getBukkitVersion();
            return bukkit != null && (bukkit.startsWith("1.8.8") || bukkit.startsWith("1.8-R") || bukkit.startsWith("1.8."));
        } catch (LinkageError | RuntimeException e) {
            return false;
        }
    }
}
