package dev.legacybridge;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Logger;
import org.bukkit.Bukkit;

/** Reports which server versions this build is tested for. */
final class TargetInfo {
    private TargetInfo() {
    }

    static void report(Logger logger) {
        Properties properties = new Properties();
        InputStream in = TargetInfo.class.getResourceAsStream("/target.properties");
        if (in == null) {
            return;
        }
        try {
            properties.load(in);
        } catch (IOException e) {
            return;
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
        String name = properties.getProperty("name", "?");
        String supported = properties.getProperty("minecraft", "");
        String warning = properties.getProperty("warning", "");
        String current = "";
        try {
            String bukkit = Bukkit.getBukkitVersion();
            if (bukkit != null) {
                int dash = bukkit.indexOf('-');
                current = dash > 0 ? bukkit.substring(0, dash) : bukkit;
            }
        } catch (LinkageError | RuntimeException ignored) {
        }
        logger.info("Built for " + name + "; the server reports " + (current.isEmpty() ? "an unknown version" : current) + ".");
        boolean known = supported.isEmpty() || current.isEmpty();
        for (String entry : supported.split(",")) {
            String trimmed = entry.trim();
            if (!trimmed.isEmpty() && current.startsWith(trimmed)) {
                known = true;
            }
        }
        if (!known) {
            logger.warning("LegacyBridge is built for " + name + " (server versions: " + supported + "), and may not work on "
                    + current + "." + (warning.isEmpty() ? "" : " " + warning));
        }
    }
}
