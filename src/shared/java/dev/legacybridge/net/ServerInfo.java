package dev.legacybridge.net;

import dev.legacybridge.api.LegacyBridgeAPI;
import java.util.Collections;
import java.util.Set;

/** Runtime configuration and shared counters for the legacy connection handlers. */
public final class ServerInfo {
    public static volatile String motd = "A Minecraft Server";
    public static volatile int online;
    public static volatile int max = 20;
    public static volatile int pingProtocol = 78;
    public static volatile String pingVersion = "1.6.4";
    public static volatile int pingLegacyProtocol = 61;
    public static volatile String pingLegacyVersion = "1.5.2";
    public static volatile boolean pingEnabled = true;
    public static volatile boolean pingViaServer = true;
    public static volatile boolean stripInvalidNameCharacters = true;
    public static volatile Set<Integer> disabled = Collections.emptySet();
    public static volatile boolean logConnections = true;
    public static volatile int stallWarnSeconds = 10;
    public static volatile String msgUnsupported = "Unsupported client version (protocol %protocol%). Alpha 1.2.6, Beta 1.0 - Beta 1.9 Prerelease 6, 1.0 - 1.6.4 and April Fools 2.0 are supported.";
    public static volatile String msgDisabled = "This server does not accept %version% clients.";
    public static volatile String msgOnlineMode = "This server is in online mode; clients older than 1.3 cannot log in. Use a newer client.";
    public static volatile boolean snapshotMapPre17 = true;
    public static volatile boolean snapshotMap17 = true;
    public static volatile boolean snapshotMapModern = true;
    public static volatile String earlyDefaultHost = "localhost";
    public static volatile boolean debug;
    public static volatile boolean trace;

    public static final String COMPRESSION_HELP = "Known incompatibility on Minecraft 26.4+: ViaBackwards 26.4 delays the server's network compression, and ViaRewind (which carries every pre-1.8 client, including 1.5/1.6) then cannot switch it off for 1.7-style connections (\"Couldn't remove compression for 1.7!\"). Fix: set network-compression-threshold=-1 in server.properties and restart. Until ViaRewind/ViaBackwards fix this, legacy clients cannot log in while compression is on.";

    private ServerInfo() {
    }

    public static String text(String template, int protocol) {
        return template.replace("%protocol%", String.valueOf(protocol))
                .replace("%version%", LegacyBridgeAPI.getVersionName(protocol));
    }
}
