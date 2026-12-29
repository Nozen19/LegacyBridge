package dev.legacybridge;

import dev.legacybridge.net.ServerInfo;
import java.io.File;
import java.io.FileInputStream;
import java.util.Properties;
import java.util.logging.Logger;
import org.bukkit.Bukkit;

/** Warns about the MingCraft 26.4+ compression incompatibility between ViaBackwards and ViaRewind. */
final class CompressionCheck {
    private CompressionCheck() {
    }

    static boolean is264OrNewer(String version) {
        if (version == null) {
            return false;
        }
        String[] parts = version.split("[-.]");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return major > 26 || major == 26 && minor >= 4;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static int threshold(File file) {
        Properties properties = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            properties.load(in);
        } catch (Exception e) {
            return Integer.MIN_VALUE;
        }
        try {
            return Integer.parseInt(properties.getProperty("network-compression-threshold", "256").trim());
        } catch (NumberFormatException e) {
            return 256;
        }
    }

    static void run(Logger logger) {
        String version = "";
        try {
            version = Bukkit.getBukkitVersion();
        } catch (LinkageError | RuntimeException ignored) {
        }
        if (is264OrNewer(version) && threshold(new File("server.properties")) >= 0) {
            logger.warning("This server runs " + version + " with network compression switched on. " + ServerInfo.COMPRESSION_HELP);
        }
    }
}
